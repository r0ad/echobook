# Tasks — add-clean-checkout-verify

## 1. 脚本与测试

- [x] 1.1 写 `scripts/tests/clean_checkout_test.sh`：断言 `--print-plan` 输出四步、导出物含 wrapper jar、缺 SDK 时非 0（先 RED）
  - Verify: `bash scripts/tests/clean_checkout_test.sh`
- [x] 1.2 实现 `scripts/verify_clean_checkout.sh`（含 `--print-plan`、`--keep`、环境检查、构建与 aapt2 验收）
  - Verify: `bash scripts/verify_clean_checkout.sh --print-plan`
- [x] 1.3 真跑一次干净检出构建，产出 APK 并通过 `check_android_apk.sh`
  - Verify: `bash scripts/verify_clean_checkout.sh` → `OK: clean checkout android build`

## 2. 收尾

- [x] 2.1 文档：`app/README.md` 加「验证干净检出可构建」，根 README 状态补一句
  - Verify: `python scripts/check_links.py`
- [ ] 2.2 全量验证：`mvnw -B verify`、`pnpm test/build/e2e`、links、compose、`openspec validate --strict`
- [ ] 2.3 合并 `--no-ff`、删 worktree、勾选提交、签出 main
  - Verify: `git status --short --branch` 为 `## main`
