# Tasks — add-ios-packaging

## 1. 配置校验

- [ ] 1.1 写 `scripts/tests/ios_config_test.sh`（正例 + 删 `bundle.iOS` 的负例），运行确认 RED（`check_ios_config.sh` 尚不存在）
- [ ] 1.2 实现 `scripts/check_ios_config.sh`（`--root`、identifier/productName/version/minimumSystemVersion/图标校验），`bash scripts/tests/ios_config_test.sh` 通过（GREEN）

## 2. 文档与边界

- [ ] 2.1 新增 `app/.env.ios.example`；重写 `app/README.md` 的 iOS 节（macOS+Xcode、developmentTeam、模拟器/真机地址、未验证声明）
- [ ] 2.2 同步根 `README.md`、`ROADMAP.md`、`AGENTS.md` 的 iOS 状态口径

## 3. 验证与合并

- [ ] 3.1 全量验证：`cd server && ./mvnw -B verify`、`cd app && pnpm test && pnpm build`、`pnpm e2e`、`python scripts/check_links.py`、`docker compose --env-file .env.example -f deploy/docker-compose.yml config`、`openspec validate add-ios-packaging --strict`
- [ ] 3.2 `--no-ff` 合并 main、删 worktree、勾选本文件并提交、签出 main
