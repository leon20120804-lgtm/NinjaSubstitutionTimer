package com.example.ninjatimer

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private val captureRequest = 701
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
        }
        root.addView(TextView(this).apply {
            text = "火影忍者手游 · 自动替身计时器\n\n规则：检测到对方查克拉减少且剩余大于0，启动15秒。4格直接变0格视为开大，不计时。计时中不重复触发。"
            textSize = 18f
            setTextColor(0xff202020)
        })
        root.addView(Button(this).apply {
            text = "① 授予悬浮窗权限"
            setOnClickListener {
                if (!Settings.canDrawOverlays(this@MainActivity)) {
                    startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
                } else startCapturePermission()
            }
        })
        root.addView(Button(this).apply {
            text = "② 开始屏幕检测"
            setOnClickListener { startCapturePermission() }
        })
        root.addView(TextView(this).apply {
            text = "首次使用：先允许悬浮窗，再点击开始，并在系统弹窗中允许录制屏幕。游戏画面不会上传。"
            textSize = 14f
            setPadding(0, 24, 0, 0)
            setTextColor(0xff555555)
        })
        setContentView(root)
    }

    private fun startCapturePermission() {
        if (!Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), captureRequest)
    }

    @Deprecated("Deprecated in Android API; retained for broad device compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == captureRequest && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra("resultCode", resultCode)
                putExtra("data", data)
            }
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(service) else startService(service)
            finish()
        }
    }
}
