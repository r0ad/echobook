# Design — fix-android-cleartext

## D1 用 debug 源集，不动 main

`app/src-tauri/gen/android/app/src/debug/AndroidManifest.xml` 只并入 debug 变体；release 仍走 Android 默认（禁止明文）。避免「为了调试把 release 也放开」的常见错误。

## D2 同时给 networkSecurityConfig

仅 `usesCleartextTraffic` 在部分 ROM 上不够稳；加一份 debug 专用 `res/xml/network_security_config.xml`，`base-config cleartextTrafficPermitted="true"`，并在 debug manifest 引用。

## D3 APK 重建时锁定 API 基址

`VITE_API_BASE_URL=http://10.0.2.2:18080` 在构建期注入，模拟器 `10.0.2.2` 映射宿主机回环；真机用局域网 IP（见 `app/.env.android.example`）。运行期仍可在「服务器」对话框覆盖。

## 风险

- 忘记重建：旧的 debug APK 不含 manifest 合并结果；验证前必须 `tauri android build --debug --apk`。
- release 若继承 debug 配置：源集隔离由 Gradle 保证，本 change 不修改 `src/main`。
