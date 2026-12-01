# Tasks — fix-desktop-launch

- [x] 1.1 先写 Rust 单测（`resolve_webview_dir` 默认/覆盖/回退、日志行含 `setup ok`），失败后实现并接入 `run()`（设置 `WEBVIEW2_USER_DATA_FOLDER`、panic 钩子、启动日志）
- [x] 1.2 为桌面默认 API 地址先加失败单测（`endpoint.test.ts`：Tauri 内无存储/无 env → `http://127.0.0.1:18080`），实现后全绿；`App.vue` 加非阻塞连接提示与设置入口
- [x] 1.3 扩展 `scripts/smoke_desktop_exe.mjs`（`--log`/`--require-log`，秒退输出日志尾部），更新对应测试脚本；在沙箱外或本机验证 exe 启动日志出现 `setup ok`
- [x] 2.1 文档：`app/README.md` 增「打不开时怎么取证」；根 README 状态与 AGENTS 同步
- [x] 2.2 全量验证：`cargo check`、`pnpm test`、`pnpm build`、`pnpm e2e`、`./mvnw -B verify`、`check_links.py`、compose config、`openspec validate --strict`
- [x] 2.3 `--no-ff` 合并 main、删 worktree、勾选提交、签出 main，按交接模板汇报
