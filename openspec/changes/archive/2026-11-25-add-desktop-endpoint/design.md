# Design — 桌面端可配置后端地址与 CORS

## Context

- `app/src/api/client.ts` 用模块常量 `BASE = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '')`；开发时 BASE 为空，靠 Vite 的 `/api` 代理。
- 打包后的 Tauri WebView 没有代理，相对路径会落到 `tauri://localhost`；构建期即使注入绝对地址，跨源请求仍需要后端 CORS。
- Windows 上 Tauri 2 的 WebView 来源是 `http://tauri.localhost`；macOS/iOS 是 `https://tauri.localhost`；`tauri://localhost` 为兼容旧配置保留。
- 后端（`eb-presentation`）目前没有任何 CORS 配置。

## Decisions

### D1 地址解析优先级与形态

`localStorage['echobook.apiBaseUrl']` → `import.meta.env.VITE_API_BASE_URL` → `''`（相对路径）。地址必须是 `http://` 或 `https://` 开头，去掉末尾 `/`；其他形态视为非法，不写入、不参与请求。

理由：运行期可改，才能让用户把桌面端指向自托管后端；构建期注入保留给「分发即固定」的镜像；相对路径保持开发体验与现有 E2E 不变。
代价：多一个 localStorage 键，需要文档说明；不做多档案。

### D2 解析函数纯化

新增 `app/src/lib/endpoint.ts`：`resolveApiBase(stored?: string, env?: string): string`，非法输入返回 `''`；client 每次请求调用 `apiBaseUrl()` 读取，不在模块加载时固化。这样保存后即时生效，无需刷新。

理由：纯函数便于 vitest；避免刷新导致未保存的讲述丢失。
代价：每次请求读一次 localStorage（可忽略）。

### D3 设置入口

`App.vue` 顶栏加「服务器」按钮（移动端隐藏），打开 `el-dialog`：输入框、保存、清除、当前生效地址提示；非法输入用 `ElMessage.warning` 提示且不关闭对话框。

理由：不引入新页面/路由，最小入口；移动端用户通常用局域网地址，本轮先不给窄屏入口（AR 后有 `VITE_API_BASE_URL` 兜底）。

### D4 后端 CORS

`eb-presentation` 新增 `WebConfig implements WebMvcConfigurer`，读 `echobook.cors.allowed-origins`（逗号分隔），默认：
`http://tauri.localhost,https://tauri.localhost,tauri://localhost,http://127.0.0.1:5173,http://localhost:5173`。
`allowedMethods=["GET","POST","OPTIONS"]`，`allowedHeaders=["*"]`，`exposedHeaders=["X-Request-Id","X-Preview-Pages"]`，`maxAge=3600`，`allowCredentials=false`。

理由：Tauri 官方来源已在默认列表，用户不必配置；可信来源显式列举，不用 `*`（未来可能带凭据）。
代价：新增一个配置项；来源不含端口时精确匹配，部署到其它端口需自行加。

### D5 测试

- `endpoint.test.ts`：stored 优先、env 回退、非法忽略、去尾斜杠。
- `CorsConfigTest`（`@SpringBootTest` + MockMvc + `@ActiveProfiles("test")`）：受信来源 OPTIONS 200/204 且头正确；`X-Request-Id` 在 expose 列表；非受信来源无 `Access-Control-Allow-Origin`。
- 现有 Playwright 不设 `VITE_API_BASE_URL`，继续走相对路径 + 代理，不应受影响。
