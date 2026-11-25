# app-shell — 干净检出可构建验证

## ADDED Requirements

### Requirement: 干净检出可复现 Android 构建

系统 SHALL 提供 `scripts/verify_clean_checkout.sh`，把当前提交（`git worktree add --detach HEAD`）检出到临时目录，在隔离环境安装依赖并构建 Android debug APK，再用 `scripts/check_android_apk.sh` 验收。

#### Scenario: 干净检出构建成功

- **WHEN** 在本机已配置 Android SDK/NDK 与 Rust android target 的前提下运行 `bash scripts/verify_clean_checkout.sh`
- **THEN** 脚本在临时目录导出 HEAD、构建出 `app-universal-debug.apk`，并输出 `OK: clean checkout android build`
- **AND** 临时目录默认删除；`--keep` 时保留并打印路径

#### Scenario: 缺少构建环境

- **WHEN** 环境缺少 `ANDROID_HOME`/`NDK_HOME` 或 Rust android target
- **THEN** 脚本以非 0 退出，并明确指出缺哪一项，不输出成功的 OK 行

### Requirement: 打印计划不执行构建

脚本 SHALL 支持 `--print-plan`，只打印导出目录、构建命令与验收命令，不安装依赖、不构建。

#### Scenario: 文档与测试引用计划

- **WHEN** 运行 `bash scripts/verify_clean_checkout.sh --print-plan`
- **THEN** 输出包含 `git archive`、`pnpm install`、`tauri android build`、`check_android_apk.sh` 四个关键步骤
- **AND** 退出码为 0，且不联网
