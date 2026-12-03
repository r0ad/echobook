# Tasks

## 1. 仓库身份与链接

- [ ] 1.1 全库将 `echobook/echobook` 统一为 `r0ad/echobook`（`REUSE.toml`、`ROADMAP.md`、`.github/ISSUE_TEMPLATE/config.yml`、`docs/12` 克隆地址），并核对没有残留旧路径
  - Verify: `grep -rn "github.com/echobook" --include="*.md" --include="*.toml" --include="*.yml" . | grep -v node_modules` 无结果

## 2. README 重写

- [ ] 2.1 状态段改为「公开预览 v0.1」并给出一分钟能读懂的能力清单与边界（迁移/长音频/印刷/正式签名未完成）
- [ ] 2.2 快速开始改成三条真实可跑路径：dev-lite + 登录、桌面壳、Docker compose；命令与当前代码一致
- [ ] 2.3 修正仓库结构、架构图模块名、路线图摘要；删掉「尚未开始」「X-Demo-User 占位」等过期描述
- [ ] 2.4 增加截图、参与方式、支持与安全报告入口、许可证摘要；核对所有相对链接
  - Verify: `python scripts/check_links.py`

## 3. 贡献与治理

- [ ] 3.1 `CONTRIBUTING.md` 命令与目录改为当前真实结构；补 PR 流程、测试命令、提交规范、good first issue
- [ ] 3.2 `GOVERNANCE.md` / `ROADMAP.md` 去掉「M0 设计阶段」，按已落地/未落地改写，保留未完成项
- [ ] 3.3 `deploy/README.md` 去掉「镜像要到 M1 才发布」的过期说明，写清本地构建方式

## 4. 发布材料

- [ ] 4.1 新增 `docs/16-发布与仓库设置.md`：仓库名/描述/topics、About、分支保护、Discussions、labels、secrets、Pages、首个 release、公告文案
- [ ] 4.2 新增 `CHANGELOG.md`（Keep a Changelog，v0.1.0）
- [ ] 4.3 修正 CI：app job 使用真实脚本（`pnpm test`、`pnpm build`），移除不存在的 lint；保留 docs/reuse/secrets job
  - Verify: `python -c "import yaml;yaml.safe_load(open('.github/workflows/ci.yml',encoding='utf-8'))"`

## 5. 验证与合并

- [ ] 5.1 全量门禁：`python scripts/check_links.py`、`pnpm test`、`pnpm build`、`./mvnw -B verify`、`docker compose --env-file .env.example config`、`openspec validate publish-open-source --strict`
- [ ] 5.2 `--no-ff` 合并到 main，删除 worktree 与分支，签出 main
