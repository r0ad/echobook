# Design — add-app-shell

## Context

后端（`server/`，Spring Boot 3.5、dev-lite H2、端口 8080）已提供完整主路径 API；`docs/03` 已定前端选型：Vue 3 + Vite + TypeScript + Pinia + Vue Router + Element Plus（桌面）/ Vant（移动，后补）+ Tauri 2。

约束：

- 认证暂用 `X-Demo-User: demo@echobook.local`（服务端 `CurrentUserResolver`）。
- 返回信封 `{code,message,data,requestId}`，成功 `code="0"`。
- SSE 事件：`conversation.state`、`message.delta`、`message.done`。
- 当前环境：Node 24.9、pnpm 10.2.1、npm 镜像 `repo.huaweicloud.com`；系统有 Microsoft Edge，无 Chrome；Rust 1.100 可用。
- 桌面 + Web 先行，Android/iOS 下一 change。

## Decisions

### D1 单一 Vue 工程 + 路由分页，不做多入口

`app/` 一个 Vite 工程，路由承载书架/讲述/会话/记忆/成稿/目录/预览；桌面与 Web 共用同一产物。理由：第一阶段页面少，多入口（shell/mobile/desktop）只会增加构建复杂度；等移动端要 Vant 时再按平台拆组件，不拆工程。

### D2 轻依赖：Element Plus + 原生 fetch，不引 axios/状态机库

请求统一走 `src/api/client.ts`（fetch + 信封解包 + 错误转 `ApiError`）；SSE 用 `fetch` + `ReadableStream` 手写解析（`EventSource` 不能带自定义头）。全局状态只用 Pinia 存「当前用户/最近打开的书」。

### D3 Playwright 用系统 Edge，不下载浏览器

`playwright.config.ts` 里 `channel: 'msedge'`，项目脚本设置 `PLAYWRIGHT_SKIP_BROWSER_DOWNLOAD=1`。理由：环境只有 Edge，下载 Chromium 不稳定；E2E 目标是验证 UI↔后端，不锁定浏览器内核。

### D4 E2E 自己起两个进程

`playwright.config.ts` 的 `webServer` 数组：一条 `pnpm dev --port 5173`，一条 `cd ../server && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite`（轮询 `/api/v1/meta` 就绪）。测试用 `page.request` 校验接口数据，再断言 DOM。

### D5 Tauri 2 薄壳

`app/src-tauri`：`tauri.conf.json` 的 `build.frontendDist = "../dist"`、`devUrl = "http://localhost:5173"`；`main.rs` 只做 `tauri::Builder::default().run(...)`；不引插件（文件选择用浏览器 `<input type=file>`，后续再换原生对话框）。Windows 构建用 WebView2（系统已有）。

## Risks

- 华为镜像可能缺最新包 → 固定版本，失败则换 `registry.npmmirror.com`。
- Tauri 首次 `cargo build` 需要下载大量 crates，可能超时 → 本 change 以 `cargo check`/`tauri build --debug` 为可验证步骤，失败则记录原因并保留配置。
- 后端 dev-lite 每次启动数据为空 → E2E 自建数据，不依赖种子。
- SSE 在 Vite 代理下可能被缓冲 → 直接在 `vite.config.ts` 配 `server.proxy['/api']` 关闭压缩并透传；或前端直连 8080（`VITE_API_BASE_URL`）。

## Migration

无数据迁移；新增目录与脚本，服务端零改动。
