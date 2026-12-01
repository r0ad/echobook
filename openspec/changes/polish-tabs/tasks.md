# Tasks

## 1. 样式

- [ ] 1.1 顶部导航活动态改主色下划线 + 焦点轮廓；`pnpm build`
- [ ] 1.2 移动端 tabbar 覆盖 Vant 变量 + 活动项短线；`pnpm build`

## 2. 视觉与验证

- [ ] 2.1 `pnpm exec playwright test --project=visual --update-snapshots` 更新基线，再跑 `pnpm e2e`
- [ ] 2.2 `pnpm test`、`pnpm build`、`./mvnw -B verify`、`check_links.py`、`compose config`、`openspec validate polish-tabs --strict`
- [ ] 2.3 `git merge --no-ff change/polish-tabs`、删 worktree、勾选并提交
