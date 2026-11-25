# Tasks — add-endpoint-diagnostics

## 1. 测试连接

- [x] 1.1 新增 `app/src/api/client.ts` 的 `probeServer(base)`，并用 `vitest` 写成功/失败两条单测（先 RED）
  - Verify: `pnpm --dir app test src/api/client.test.ts`
- [x] 1.2 在「服务器」对话框加「测试连接」按钮与结果区（成功显示应用名+版本，失败显示原因，不保存）
  - Verify: `pnpm --dir app build`

## 2. 跨域与持久化验收

- [x] 2.1 新增 `app/e2e/desktop/server-dialog.spec.ts`：测试连接成功 → 保存 → 建书 → 刷新后书仍在、localStorage 保留
  - Verify: `pnpm --dir app e2e --project=desktop`
- [x] 2.2 非法地址场景：`ftp://` 被拒且不覆盖已保存地址
  - Verify: `pnpm --dir app e2e --project=desktop`

## 3. 收尾

- [x] 3.1 文档：`app/README.md` 补三种失败排查（地址错/后端没启动/CORS 未放行）；根 README 状态补一句
  - Verify: `python scripts/check_links.py`
- [x] 3.2 全量验证：`mvnw -B verify`、`pnpm test/build/e2e`、links、compose config、`openspec validate --strict`
  - Verify: 全部通过并贴数字
- [ ] 3.3 `git merge --no-ff change/add-endpoint-diagnostics`、删 worktree、勾选并提交
  - Verify: `git status --short --branch` 为 `## main`
