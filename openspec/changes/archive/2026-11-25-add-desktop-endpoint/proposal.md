# Change: 桌面端可配置后端地址与后端 CORS 放行

## Why

打包后的 Tauri 桌面应用把 `BASE` 解析为空串，所有请求发到 WebView 自身来源（`tauri://localhost` / `http://tauri.localhost`），后端收不到；即使构建时注入绝对地址，WebView 的跨源请求也会被浏览器 CORS 拦截。现在桌面安装包能构建、能装，但连不上后端，四端「界面到后端跑通」在桌面打包形态下是断的。

## What Changes

- 前端新增运行期后端地址解析：`localStorage` 里保存的地址优先，其次构建期 `VITE_API_BASE_URL`，都没有则用相对路径（开发代理）。
- 顶栏新增「服务器」入口：查看/修改/清除后端地址，保存即时生效（无需重载），非法地址不保存并提示。
- 后端新增 CORS 放行：可配置允许来源（默认包含 Tauri 的 `http://tauri.localhost`、`https://tauri.localhost`、`tauri://localhost` 与本地开发 5173），暴露 `X-Request-Id`、`X-Preview-Pages`。
- 补测试与文档：地址解析单测、CORS 集成测试、桌面连接说明。

## Impact

- Affected specs: `app-shell`（运行期后端地址）、`platform-foundation`（CORS）
- Affected code: `app/src/lib/endpoint.ts`（新增）、`app/src/api/client.ts`、`app/src/App.vue`、`app/src/lib/endpoint.test.ts`（新增）、`server/eb-presentation` 的 CORS 配置、`server/eb-bootstrap` 的集成测试与 `application.yml`、`app/README.md`、根 `README.md`
- 无新依赖；不影响开发模式（相对路径 + Vite 代理）与现有 Playwright 用例。

## Non-goals

- 不做登录/鉴权（仍用 `X-Demo-User`）。
- 不做 HTTPS/证书管理。
- 不做多后端配置档案与自动发现。
