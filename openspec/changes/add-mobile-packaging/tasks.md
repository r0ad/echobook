# Tasks — add-mobile-packaging

## 1. Android 工程与构建

- [ ] 1.1 生成 1024 源图与图标集（`pnpm tauri icon`），`tauri android init` 生成 `gen/android`，提交工程骨架
- [ ] 1.2 `pnpm tauri android build --debug --apk` 产出 APK，记录 SDK/NDK/JDK 版本
- [ ] 1.3 `scripts/check_android_apk.sh` 对 APK 断言包名/版本/minSdk；失败退出非 0

## 2. 移动端配置

- [ ] 2.1 新增 `app/.env.android.example`（模拟器/真机两种基址），README 写明构建注入
- [ ] 2.2 debug 网络安全配置允许明文 HTTP；release 不放开（用清单/配置检查确认）

## 3. iOS 与文档

- [ ] 3.1 `tauri.conf.json` 增加 iOS 最低版本/团队占位；`app/README.md` 写 macOS 构建步骤与「未验证」边界
- [ ] 3.2 README/ROADMAP/AGENTS 更新移动端状态、命令与计数

## 4. 验证与合并

- [ ] 4.1 全量验证：`pnpm test`、`pnpm build`、`pnpm e2e`、`./mvnw -B verify`、`check_links.py`、compose config、`openspec validate --strict`、`scripts/check_android_apk.sh`
- [ ] 4.2 `--no-ff` 合并 main、删 worktree、签出 main、勾选本文件并提交
