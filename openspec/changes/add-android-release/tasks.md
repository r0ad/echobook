# Tasks — add-android-release

## 1. 签名配置与校验

- [x] 1.1 写 `scripts/check_android_release.sh`（定位 AAB、大小断言、`--require-signed` 用 jarsigner 验证），运行确认当前无产物/无签名 → RED
- [x] 1.2 `app/src-tauri/gen/android/app/build.gradle.kts` 的 release build type 读取 `ECHOBOOK_ANDROID_KEYSTORE_PATH/KEY_ALIAS/KEYSTORE_PASSWORD/KEY_PASSWORD`；齐全时签名，缺失时日志提示未签名
- [x] 1.3 用临时 keystore 构建 release AAB（`pnpm tauri android build --target aarch64`），`bash scripts/check_android_release.sh --require-signed` 通过（GREEN），随后删除临时 keystore

## 2. 文档与验证

- [x] 2.1 更新 `app/.env.android.example`、`app/README.md`（生成 keystore/构建/CI secret）、根 `README.md`、`ROADMAP.md`、`AGENTS.md`
- [x] 2.2 全量验证：`cd server && ./mvnw -B verify`、`cd app && pnpm test && pnpm build`、`pnpm e2e`、`python scripts/check_links.py`、`docker compose --env-file .env.example -f deploy/docker-compose.yml config`、`openspec validate add-android-release --strict`
- [ ] 2.3 `--no-ff` 合并 main、删 worktree、勾选本文件并提交、签出 main
