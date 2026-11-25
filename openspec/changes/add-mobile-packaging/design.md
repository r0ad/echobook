# Design — add-mobile-packaging

## 现状

- `app/src-tauri/` 只有桌面配置：`tauri.conf.json` 里 `bundle.active=false`、窗口 1200×840、`frontendDist=../dist`。
- 图标只有 `icons/icon.png`（512）与 `icon.ico`，没有 Android 密度集与 iOS AppIcon。
- Android SDK 已存在：`D:\Programs\Android\SDK`，platform 35/36/37、build-tools 36/37、NDK 28.2、Java 21（Android Studio JBR）。
- Rust 已装 android targets（aarch64/armv7/i686/x86_64-linux-android）。
- Tauri CLI 2.12.6；`gen/android` 尚未生成。

## 决策

### D1 · 提交 `gen/android`，而不是每次构建时生成

`tauri android init` 生成的工程包含 Gradle wrapper、`AndroidManifest.xml`、`build.gradle.kts`、`MainActivity.kt`。
这是构建输入的一部分，**提交**可以让 CI/新克隆无需先跑 init；代价是 Tauri 升级时需要重新 init 并合并差异。
在 `app/src-tauri/.gitignore` 里只忽略 `gen/android/.gradle`、`build/` 等构建产物，不忽略工程本身。

### D2 · 图标用 `tauri icon` 生成，源图 1024

Tauri 的 `tauri icon` 会从一张 1024×1024 PNG 生成 Android 各密度 + iOS AppIcon 集。
现有 `icon.png` 只有 512，先放大/重绘到 1024 再执行；生成的 `icons/android/**`、`icons/ios/**` 一并提交。

### D3 · 明文 HTTP 只走 debug 的 network security config

Android 9+ 默认禁止 cleartext。为了连 `10.0.2.2` / 局域网后端，在 `gen/android/app/src/debug/res/xml/network_security_config.xml`
里放开 cleartext，并在 **debug** 的 `AndroidManifest.xml`（`src/debug/AndroidManifest.xml`）引用它；
main 清单不加。release 保持默认，符合规格。

### D4 · API 基址继续用 `VITE_API_BASE_URL`

`src/api/client.ts` 已经读取 `import.meta.env.VITE_API_BASE_URL`，不新增运行时开关。
新增 `app/.env.android.example`：
- 模拟器：`VITE_API_BASE_URL=http://10.0.2.2:18080`
- 真机：`VITE_API_BASE_URL=http://<宿主机局域网IP>:18080`
构建命令通过环境变量注入；README 写清「后端要监听 0.0.0.0 或局域网地址」。

### D5 · 验收用 aapt2，不依赖设备/模拟器

本机没有 emulator/system image，装模拟器镜像体积大且不稳。用 `aapt2 dump badging` 读取 APK：
断言 `package: name='cn.echobook.app'`、`versionName='0.1.0'`、`sdkVersion:'24'`。
脚本 `scripts/check_android_apk.sh` 接受 APK 路径参数，缺省找 debug 产物；退出码可进 CI。
真机安装/运行不在本切片验收内，文档写明。

### D6 · iOS 只交付配置与步骤

`tauri ios init/build` 需要 macOS + Xcode，本机是 Windows，无法验证。
在 `tauri.conf.json` 的 `bundle.iOS` 写最低系统版本与开发团队占位；`app/README.md` 给步骤并明确「未验证」。

## 备选与不选

| 方案 | 不选理由 |
|---|---|
| Capacitor/Cordova 代替 Tauri 移动端 | 目标硬约束是 Tauri 2，换壳等于推翻技术选型 |
| 每次 CI 里 `tauri android init` | 生成物含可定制清单/主题，每次生成会丢改动；且 CI 需要先跑 init 才能缓存 Gradle |
| 用 WebView 的 file:// 打离线包 | 与 API 主路径无关，P1 不解决离线 |
| 模拟器截图验收 | 本机无 emulator 镜像；先以 APK 构建 + 清单断言为准 |
