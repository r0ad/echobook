# Proposal — add-mobile-packaging

## Why

桌面与 Web 界面已经在真实后端上跑通（Playwright 全链）。但「四端」里 Android / iOS 还是空白：
`app/` 只有 Tauri 桌面壳的 `src-tauri/`，没有移动端工程、没有图标集、没有移动端构建产物，
README 只能写「Android/iOS 尚未开始」。目标要求先桌面 + Web、再补 Android/iOS，现在到了这一步。

Tauri 2 的移动端不是「换个 target 编译」：需要 `tauri android init` 生成 Gradle 工程、按平台生成图标、
准备 SDK/NDK 与签名配置，WebView 里的 API 基址也不能再用 `127.0.0.1`。这些都需要一次可验证的落地，
而不是只在文档里说「支持」。

## What Changes

1. **Android 工程与 debug APK**：用 Tauri CLI 生成 `app/src-tauri/gen/android`，提交进仓库；
   用现有 Android SDK（platform 35/36、build-tools 36/37、NDK 28.2）构建 debug APK。
2. **可判定的构建验收**：新增 `scripts/check_android_apk.sh`，用 `aapt2 dump badging` 断言
   包名 `cn.echobook.app`、版本号与 minSdk；构建产物落在固定路径，脚本可重复执行。
3. **移动端 API 基址**：沿用 `VITE_API_BASE_URL`，新增 `app/.env.android.example`
   （模拟器 `10.0.2.2`、真机局域网 IP 两种写法），并在 README/`app/README.md` 说明构建时注入。
4. **调试期明文 HTTP**：仅 debug 构建允许 cleartext（通过 Android 网络安全配置），release 不放开。
5. **iOS 就绪而不是假装构建**：补 iOS 侧的 Tauri 配置与 `docs` 说明；
   明确写出「Windows 上无法构建 iOS，需要 macOS + Xcode」，不宣称通过。
6. **文档与计数**：README、ROADMAP、AGENTS 更新移动端状态与命令。

## Impact

- 新增：`app/src-tauri/gen/android/**`（生成工程，含 Gradle wrapper）、`app/src-tauri/icons/android/**`、
  `app/.env.android.example`、`scripts/check_android_apk.sh`、`app/src-tauri/tauri.android.conf.json`（如需要）。
- 修改：`app/package.json`（mobile 脚本）、`app/src-tauri/tauri.conf.json`（iOS 最低版本/窗口标识）、
  `README.md`、`app/README.md`、`ROADMAP.md`、`AGENTS.md`。
- 不涉及服务端 API；不新增运行时依赖（Rust 侧沿用 Tauri 2 已有 crate）。

## 不做什么

- 不做 iOS 真机/模拟器构建（本机没有 macOS/Xcode）；只交付配置与步骤。
- 不做应用商店签名、上架材料、推送、录音权限（录音是 P2）。
- 不把 WebView 打包成离线可写、不解决跨域 Cookie（登录仍是 `X-Demo-User` 占位）。
