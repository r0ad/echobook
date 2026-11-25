# Design — add-android-release

## 决策

### D1 签名材料只从环境变量读

- 变量：`ECHOBOOK_ANDROID_KEYSTORE_PATH`、`ECHOBOOK_ANDROID_KEY_ALIAS`、`ECHOBOOK_ANDROID_KEYSTORE_PASSWORD`、`ECHOBOOK_ANDROID_KEY_PASSWORD`。
- **理由**：keystore 与密码属于机密；`keystore.properties` 很容易被误提交（历史上已有 `*.jar` 被 gitignore 误伤的教训）。环境变量同时适配本地与 CI secret。
- 不提供默认值、不写死路径。

### D2 缺变量时「构建成功但未签名」

- Gradle 在 release build type 里判断四变量齐全且文件存在；齐全才 `signingConfig = ...`。
- 缺失时 `logger.lifecycle` 输出「未设置 ECHOBOOK_ANDROID_*，release 产物未签名，不能上架」。
- **理由**：让没配密钥的贡献者仍能构建，但绝不把未签名产物说成可发布。

### D3 校验脚本用 jarsigner

- `scripts/check_android_release.sh`：
  1) 在 `app/src-tauri/gen/android/app/build/outputs/bundle/**` 找最新 `.aab`；
  2) 断言存在且 > 1 MB；
  3) 带 `--require-signed` 时执行 `jarsigner -verify`，匹配 `jar verified`，否则非零退出。
- 同目录脚本风格（`check_android_apk.sh`、`check_desktop_bundle.sh`）保持一致：只读、幂等、中文输出。

### D4 不提交密钥，验证用临时 keystore

- 本机验证时用 `keytool -genkeypair` 在临时目录生成一次性 keystore，构建后用 `jarsigner` 验证，然后删除临时目录与产物之外的副本。
- 提交内容只包含「如何生成/如何注入」的文档，不包含任何密码。

### D5 AAB 为主，APK 可选

- 上架 Google Play 用 AAB；国内分发可另出 APK。本轮验收以 AAB 为准，`--apk` 仍可用。
- Tauri CLI：`pnpm tauri android build --target aarch64`（默认产出 AAB）；需要 APK 时加 `--apk`。

## 风险

- Release 构建需下载 Gradle 依赖与编译 Rust，耗时较长；本机用 `CARGO_TARGET_DIR` 复用缓存。
- `jarsigner` 对 AAB 的 v1 签名验证通常有效；若 Gradle 只做 v2+，`jarsigner` 可能提示未签名——此时以 `apksigner verify` 或 Gradle 输出为准，并在脚本里降级为「存在 does not verify」提示。**本轮先用 jarsigner 实测**。
- 真机安装/上架仍需 Play Console 账号与包名占用；本轮不涉及。
