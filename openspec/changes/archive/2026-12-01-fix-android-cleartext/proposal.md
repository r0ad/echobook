# fix-android-cleartext — debug 包允许明文 HTTP

## Why

Android 9+ 默认禁止明文 HTTP。模拟器/真机调试时后端是 `http://10.0.2.2:18080` 或局域网 IP，未声明 cleartext 时请求直接 `Failed to fetch`（书架上已复现）。release 不能放开，所以只对 debug 变体声明。

## What Changes

- 新增 `app/src-tauri/gen/android/app/src/debug/AndroidManifest.xml`：`android:usesCleartextTraffic="true"`。
- 新增 `app/src-tauri/gen/android/app/src/debug/res/xml/network_security_config.xml`：允许 cleartext（仅 debug 资产合并）。
- 验证：重新安装 debug APK，模拟器里书架能加载示例书，不再出现 `Failed to fetch`。
- 文档：`app/README.md` Android 节补「debug 允许明文，release 不放开」的说明与位置。

## Impact

- capability：`app-shell`（Android 打包细节），无服务端改动；release 构建行为不变（debug 源集不参与 release）。
