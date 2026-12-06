# 只有安卓手机时，在线编译 APK

本项目附带 GitHub Actions 云端编译配置。无需在手机安装 Android Studio，但需要 GitHub 账号和手机浏览器。

1. 在 GitHub 网站创建一个新的 Public 或 Private repository（仓库）。
2. 将本项目文件夹内的所有文件和文件夹上传到仓库根目录。注意：要上传解压后的项目内容，不能只上传 ZIP 文件。
3. 上传完成后，打开仓库的 Actions 页面，选择 “Build Android APK”，点击 “Run workflow”。如果首次没有显示该工作流，先刷新页面。
4. 等待工作流变成绿色成功状态，打开该次运行记录，在 Artifacts 区域下载 `NinjaSubstitutionTimer-debug-apk`。
5. 解压下载的 artifact ZIP，找到 `app-debug.apk`，点击安装。若系统提示，允许浏览器或文件管理器“安装未知应用”。

注意：这是 debug 测试包，不是 Play 商店发布包。首次运行需要授予悬浮窗和屏幕录制权限。识别坐标按提供的 1536×960 截图预设，必须在实际手机上校准，不能保证不同分辨率直接准确工作。
