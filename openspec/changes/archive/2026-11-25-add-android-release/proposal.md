# Change: add-android-release

## Why

Android 目前只有 debug APK（可安装、不可上架）。要发给真实用户或上架，需要 **release 签名** 的 AAB/APK；签名材料是密钥，不能进仓库，也不能写死在 gradle 里。

## What Changes

- `app/src-tauri/gen/android/app/build.gradle.kts` 的 release build type 支持从环境变量读取签名材料：
  `ECHOBOOK_ANDROID_KEYSTORE_PATH`、`ECHOBOOK_ANDROID_KEY_ALIAS`、`ECHOBOOK_ANDROID_KEYSTORE_PASSWORD`、`ECHOBOOK_ANDROID_KEY_PASSWORD`。
- 四个变量齐全且 keystore 文件存在时，release 产物签名；缺任一变量时构建继续但产物未签名，并在 Gradle 日志里明确说明（不静默）。
- 新增 `scripts/check_android_release.sh`：定位 AAB、断言大小；`--require-signed` 时用 `jarsigner -verify` 断言签名有效。
- `.env.android.example` 增加签名变量说明；文档给出本地生成 keystore、构建、CI secret 的做法。
- **不生成、不提交任何 keystore / 密码**；本机验证用临时 keystore，验证后删除。

## Impact

- Affected specs: `app-shell`（release 签名与产物校验）
- Affected code: `app/src-tauri/gen/android/app/build.gradle.kts`、`scripts/check_android_release.sh`、`app/.env.android.example`
- Affected docs: `app/README.md`、`README.md`、`ROADMAP.md`、`AGENTS.md`
