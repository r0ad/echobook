# tasks：add-full-chain-e2e

## 1. 全链 E2E

- [x] 1.1 写 `FullChainE2ETest`（建书 → 讲述 → 照片 → 会话 → 记忆 → 成稿 → 目录 → PDF → 再预览），先运行并记录失败/暴露的问题
- [x] 1.2 若 1.1 暴露链路问题，按最小修复处理并记录 Ruling；若全绿，记录「无需生产改动」
- [x] 1.3 写 `real-llm` 标签的全链冒烟变体（缺 key skip），本地用 `.env` 的 key 手动跑一次

## 2. CI 与文档

- [x] 2.1 `.github/workflows/ci.yml` build job 安装 `fonts-noto-cjk`
- [x] 2.2 README/AGENTS/ROADMAP 同步测试数与「全链 E2E 已落地」；docs/08 验收条目引用 `FullChainE2ETest`
- [x] 2.3 全量验证：`./mvnw -B verify`、`python scripts/check_links.py`、`docker compose --env-file .env.example config`、`openspec validate add-full-chain-e2e --strict`
- [ ] 2.4 `--no-ff` 合并 main、删 worktree、勾选本文件并提交
