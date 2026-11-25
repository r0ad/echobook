# add-clean-checkout-verify — 干净检出可构建 Android 的可执行验证

## Why

`fix-android-wrapper-jar` 修过「干净检出缺 gradle-wrapper.jar」，但当时只在 worktree 里手工验证；仓库没有一条命令能证明「把已提交的文件导出到空目录后，Android 仍能构建」。下次有人再误加 `*.jar` 忽略、或漏提交生成文件，问题会推迟到 CI 或新贡献者才暴露。

本轮把这条验证固化成脚本：从 `git archive HEAD` 导出（不带 `.git`、不带本地 node_modules/target），在临时目录安装依赖并构建 debug APK，用现有 aapt2 脚本验收。

## What Changes

- 新增 `scripts/verify_clean_checkout.sh`：默认真实构建；`--print-plan` 只打印步骤与关键路径，供文档/测试引用；`--keep` 保留临时目录便于排查。
- 新增 `scripts/tests/clean_checkout_test.sh`：断言 `--print-plan` 可运行、导出物包含 `gradle-wrapper.jar`、脚本对缺失 SDK 给出可读跳过/失败。
- `app/README.md` 增加「验证干净检出可构建」一节；根 README 状态补一句。
- 不新增依赖；不改产品代码。

## Impact

- capability：`app-shell`（构建可复现性）。
- 脚本依赖：git、bash、pnpm、Rust android targets、Android SDK/NDK（已在本机配置）。缺 SDK 时明确跳过而不是假通过。
- 耗时：一次完整构建 3–6 分钟，属于手动/CI 前校验，不进入 `pnpm e2e`。
