# EchoBook 界面（桌面 + Web）

Vue 3 + Vite + TypeScript + Pinia + Vue Router + Element Plus，一套代码服务 Web 和 Tauri 2 桌面壳。
Android / iOS 打包尚未开始（P2）。

## 本地运行

后端（dev-lite，固定 18080；8080 落在 Windows 保留端口段）：

```bash
cd ../server
./mvnw -DskipTests package
java -jar eb-bootstrap/target/eb-bootstrap-0.1.0-SNAPSHOT.jar \
  --spring.profiles.active=dev-lite --server.port=18080
```

前端：

```bash
cd app
pnpm install
pnpm dev          # http://127.0.0.1:5173
```

Vite 把 `/api` 代理到 `http://127.0.0.1:18080`，可用 `ECHOBOOK_API_URL` 覆盖。
演示用户由 `X-Demo-User: demo@echobook.local` 注入，dev-lite 启动时会自动建这个用户和一本示例书。

## 命令

| 命令 | 作用 |
|---|---|
| `pnpm dev` | 开发服务器 |
| `pnpm build` | `vue-tsc --noEmit` + 生产构建 |
| `pnpm test` | Vitest 单元测试（`src/**/*.test.ts`） |
| `pnpm e2e` | Playwright 全链（Edge；自起 vite，复用或自起 18080 后端） |
| `pnpm tauri dev` | Tauri 桌面窗口（需 Rust 工具链） |
| `pnpm tauri build` | 桌面安装包（需签名/图标） |

## 页面

`/` 书架 → `/books/:id` 讲述（文字 + 照片）→ `conversation` 追问 → `memory` 记忆 → `draft` 成稿 → `outline` 目录 → `preview` PDF。

## 已知边界

- 登录是占位（`X-Demo-User`），真实账号/邀请未接。
- 照片只上传、列表展示，尚未进入 PDF 排版。
- 会话为 SSE 回放最后一条回复；逐字流式生成是 P2。
- Element Plus 全量引入，主包约 1 MB；后续按需引入或拆包。
