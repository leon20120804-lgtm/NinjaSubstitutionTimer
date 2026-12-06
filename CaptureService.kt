package com.example.ninjatimer

import android.app.*
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import android.view.Gravity
import android.view.WindowManager
import android.widget.TextView
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

class CaptureService : Service() {
    private var projection: MediaProjection? = null
    private var reader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var overlay: TextView? = null
    private var windowManager: WindowManager? = null
    private var worker: HandlerThread? = null
    private var handler: Handler? = null
    private var screenW = 0
    private var screenH = 0
    private var previousCount: Int? = null
    private var countdownEnd = 0L
    private val counting = AtomicBoolean(false)
    private var lastUiSecond = -1L

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotificationChannel()
        val notification = Notification.Builder(this, "capture")
            .setContentTitle("替身计时器正在检测")
            .setContentText("正在本机识别对方查克拉")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        startForeground(9, notification)
        val code = intent?.getIntExtra("resultCode", Activity.RESULT_CANCELED) ?: Activity.RESULT_CANCELED
        @Suppress("DEPRECATION")
        val data = if (Build.VERSION.SDK_INT >= 33) intent?.getParcelableExtra("data", Intent::class.java) else intent?.getParcelableExtra("data")
        if (code != Activity.RESULT_OK || data == null) { stopSelf(); return START_NOT_STICKY }
        startCapture(code, data)
        return START_NOT_STICKY
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel("capture", "替身计时器", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun startCapture(resultCode: Int, data: Intent) {
        val metrics = resources.displayMetrics
        screenW = metrics.widthPixels
        screenH = metrics.heightPixels
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(resultCode, data)
        worker = HandlerThread("chakra-reader").also { it.start() }
        handler = Handler(worker!!.looper)
        reader = ImageReader.newInstance(screenW, screenH, PixelFormat.RGBA_8888, 2)
        reader!!.setOnImageAvailableListener({ source ->
            val image = source.acquireLatestImage() ?: return@setOnImageAvailableListener
            try { processImage(image) } finally { image.close() }
        }, handler)
        virtualDisplay = projection!!.createVirtualDisplay("chakra-capture", screenW, screenH, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader!!.surface, null, handler)
        showOverlay()
    }

    private fun showOverlay() {
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        val label = TextView(this).apply {
            text = "替身检测中\n等待查克拉变化"
            textSize = 14f
            setTextColor(0xffffffff.toInt())
            setBackgroundColor(0xdd202020.toInt())
            setPadding(18, 12, 18, 12)
        }
        val params = WindowManager.LayoutParams(WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT).apply { gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL; y = 90 }
        windowManager?.addView(label, params)
        overlay = label
    }

    private fun processImage(image: Image) {
        val count = detectChakra(image)
        val now = SystemClock.elapsedRealtime()
        val old = previousCount
        if (old != null && !counting.get()) {
            if (old == 4 && count == 0) {
                // 四格瞬间归零：按用户规则判定开大，不启动计时。
                previousCount = count
            } else if (count in 1..3 && count < old) {
                countdownEnd = now + 15_000L
                counting.set(true)
                previousCount = count
            } else {
                previousCount = count
            }
        } else if (old == null) {
            previousCount = count
        } else {
            // 计时中不因后续查克拉变化重置15秒；持续更新基准，避免冷却结束后误触发。
            previousCount = count
        }

        if (counting.get()) {
            val remainMs = countdownEnd - now
            if (remainMs <= 0) {
                counting.set(false)
                previousCount = count
                updateOverlay("替身冷却结束\n查克拉：$count 格")
            } else {
                val sec = (remainMs + 999) / 1000
                if (sec != lastUiSecond) {
                    lastUiSecond = sec
                    updateOverlay("对方替身冷却\n${sec} 秒")
                }
            }
        } else {
            updateOverlay("自动检测中\n对方查克拉：$count 格")
        }
    }

    // 依照用户截图的横屏布局：右上角查克拉点位；按屏幕比例适配分辨率。
    private fun detectChakra(image: Image): Int {
        val plane = image.planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val w = image.width
        val h = image.height
        val centers = floatArrayOf(0.821f, 0.839f, 0.857f, 0.875f)
        var active = 0
        for (cx in centers) {
            val xCenter = (w * cx).toInt()
            val yCenter = (h * 0.101f).toInt()
            var orange = 0
            var samples = 0
            for (dy in -7..7 step 2) for (dx in -7..7 step 2) {
                val x = (xCenter + dx).coerceIn(0, w - 1)
                val y = (yCenter + dy).coerceIn(0, h - 1)
                val index = y * rowStride + x * pixelStride
                if (index + 2 >= buffer.limit()) continue
                val r = buffer.get(index).toInt() and 255
                val g = buffer.get(index + 1).toInt() and 255
                val b = buffer.get(index + 2).toInt() and 255
                // 橙黄查克拉高亮：红高、绿中高、蓝低。
                if (r > 170 && g > 65 && g < 230 && b < 105 && r > g * 1.08) orange++
                samples++
            }
            if (samples > 0 && orange.toFloat() / samples >= 0.18f) active++
        }
        return active.coerceIn(0, 4)
    }

    private fun updateOverlay(text: String) {
        handler?.post { overlay?.text = text }
    }

    override fun onDestroy() {
        try { virtualDisplay?.release(); reader?.close(); projection?.stop() } catch (_: Exception) {}
        try { overlay?.let { windowManager?.removeView(it) } } catch (_: Exception) {}
        worker?.quitSafely()
        super.onDestroy()
    }
}
