# 工具箱

本地 Android 媒体工具箱，Kotlin + Jetpack Compose。

## 功能

**视频工具**
- 抖音无水印下载
- 视频提取音频
- 视频导出帧
- 视频补帧（60fps）

**GIF 工具**
- 视频转 GIF
- 图片制作 GIF
- 编辑 GIF
- GIF 压缩 / 转视频 / 分解 / 裁剪 / 旋转 / 倒放 / 播放 / 添加水印
- 实况照片转 GIF（安卓 Motion Photo）

> 当前状态：应用骨架与工具首页（v0.7），各工具功能界面待接入。

## 构建

APK 由 GitHub Actions 云编译：每次 push 到 `main` 自动执行 `.github/workflows/android.yml`，构建完成后在 Actions 运行页的 Artifacts 下载 `toolbox-release-apk`。

本地构建需要 JDK 17 与 Android SDK：

```bash
./gradlew :app:assembleRelease
```

- `minSdk 26`
- `compileSdk / targetSdk 35`
- 包名：`com.haoanlan.toolbox`
