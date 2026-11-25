# Tasks — add-desktop-smoke

## 1. 冒烟脚本

- [x] 1.1 先写 `scripts/tests/desktop_smoke_test.sh`（缺产物 → SKIP/2；瞬间退出 → FAIL/1；有产物 → OK/0），运行确认 RED（脚本不存在）
- [x] 1.2 实现 `scripts/smoke_desktop_exe.mjs`（`--exe`/`--wait-ms`，spawn、存活判定、进程树清理、SKIP 语义），测试转绿

## 2. 文档与验证

- [x] 2.1 `app/README.md` 增「启动冒烟」；根 `README.md` 状态补一句；`AGENTS.md`/`ROADMAP.md` 同步
- [x] 2.2 真跑：构建 release exe（如已有则复用）→ `node scripts/smoke_desktop_exe.mjs` → OK；跑 `mvnw -B verify`、`pnpm test/build/e2e`、links、compose、openspec validate
- [x] 2.3 `git merge --no-ff` 合并、删 worktree、勾选并提交、main 复跑冒烟
