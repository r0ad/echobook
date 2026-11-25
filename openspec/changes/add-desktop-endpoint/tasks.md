# Tasks — add-desktop-endpoint

## 1. 前端地址解析与入口

- [ ] 1.1 新增 `app/src/lib/endpoint.ts`（`resolveApiBase(stored, env)`）与 `app/src/lib/endpoint.test.ts`（4 用例）；先跑 `pnpm test` 确认 RED
- [ ] 1.2 `app/src/api/client.ts` 改为每次请求调用 `apiBaseUrl()`（localStorage → env → ''），`pnpm test` 通过
- [ ] 1.3 `app/src/App.vue` 顶栏「服务器」对话框（查看/保存/清除/非法提示）；`pnpm build` 与 `pnpm test` 通过

## 2. 后端 CORS

- [ ] 2.1 先写 `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/CorsConfigTest.java`（受信 OPTIONS、expose 头、非受信不放行），确认 RED
- [ ] 2.2 实现 `eb-presentation` 的 `WebConfig`（`echobook.cors.allowed-origins`，默认含 Tauri 三来源与 5173），`application.yml` 暴露配置；`./mvnw -B verify` 通过

## 3. 文档与验收

- [ ] 3.1 更新 `app/README.md`（桌面连接自托管后端：设置入口、`VITE_API_BASE_URL` 构建注入、CORS 说明）与根 `README.md` 状态
- [ ] 3.2 全量验证：`./mvnw -B verify`、`pnpm test`、`pnpm build`、`pnpm e2e`、`python scripts/check_links.py`、compose config、`openspec validate add-desktop-endpoint --strict`
- [ ] 3.3 `--no-ff` 合并 main、删 worktree、勾选本文件并提交、签出 main
