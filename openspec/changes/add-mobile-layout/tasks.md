# Tasks — add-mobile-layout

- [x] 1.1 引入 `vant` 并在 `app/src/main.ts` 注册；`App.vue` 增加移动端 Tabbar（书架/讲述/会话/记忆/目录）
- [x] 1.2 `styles.css` 增加 ≤768px 适配（顶部导航隐藏、按钮全宽、底部安全区）
- [x] 1.3 `playwright.config.ts` 增加 `mobile` project；新增 `e2e/mobile-shell.spec.ts`（先跑失败，再通过）
- [ ] 2.1 同步 `app/README.md`、`README.md`、`ROADMAP.md`、`AGENTS.md` 的状态与验证命令
- [ ] 2.2 全量验证：`pnpm test`、`pnpm build`、`pnpm e2e`（桌面+mobile）、`mvnw -B verify`、`check_links.py`、compose config、`openspec validate --strict`
- [ ] 2.3 `--no-ff` 合并 main、删 worktree、签出 main、勾选提交
