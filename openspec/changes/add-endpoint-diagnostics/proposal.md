# add-endpoint-diagnostics — 服务器地址「测试连接」与跨域可用性验收

## Why

上一轮（add-desktop-endpoint）把后端地址做成运行期可配置，但用户保存前无法确认地址是否可达：填错只能等到下一个请求失败，且失败提示来自业务接口，分不清「地址错 / 后端没启动 / CORS 被拦」。打包后的桌面应用最常遇到的正是这三类问题。

本轮在「服务器」对话框里加一个显式的「测试连接」动作，并用 Playwright 从界面验证「绝对地址 + 跨域 + 持久化 + 建书」这条真实路径。

## What Changes

- `app/src/api/client.ts` 新增 `probeServer(base)`：请求 `{base}/api/v1/meta`，5 秒超时，返回成功信息（应用名/版本）或可读失败原因。
- 「服务器」对话框新增「测试连接」按钮与结果区；成功显示「连接成功 · 回声册 0.1.0」，失败显示「连接失败：…」；测试不保存地址。
- 新增 Playwright 用例：打开对话框 → 填绝对后端地址 → 测试连接成功 → 保存 → 建书成功 → 刷新后地址仍在、书仍在。
- 新增 2 条 `probeServer` 单测（成功/失败），覆盖非 2xx 与网络错误。
- 文档补充：地址填错、后端未启动、CORS 未放行三种排查路径。

## Impact

- 影响 capability：`app-shell`（新增）。
- 代码：`app/src/api/client.ts`、`app/src/App.vue`、`app/src/styles.css`、`app/e2e/desktop/`、`app/src/api/client.test.ts`。
- 无新增依赖，无后端改动（CORS 白名单已在上一轮就位）。
