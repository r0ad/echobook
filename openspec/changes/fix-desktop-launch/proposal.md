## Why

PC 客户端双击后直接退出，用户拿不到任何提示。复现证据（2026-12-01，本机）：

- `app/src-tauri/target/release/echobook.exe` 启动 8 秒内退出，stderr：
  `thread 'main' panicked ... Failed to setup app: 拒绝访问。 (os error 5)`（`tauri-2.12.7/src/app.rs:1444`）。
- WebView2 Runtime 已安装（135.0.3179.98），NSIS/MSI 产物存在，排除运行时缺失。
- 应用没有写任何启动日志，用户侧无法提供错误信息；打包后的前端默认用相对地址请求 API，即使窗口起来也连不上后端，表现为空白/错误。

Windows 上 `os error 5` 常见于 WebView2 用户数据目录不可写（默认目录被安全软件/权限/旧实例占用）。当前代码没有显式指定数据目录，也没有兜底。

## What Changes

- Tauri 启动阶段显式设置可写的 WebView2 用户数据目录：`%LOCALAPPDATA%\EchoBook\WebView2`，失败时回退到 `%TEMP%\EchoBook\WebView2` 并记录。
- 新增文件日志 `%LOCALAPPDATA%\EchoBook\logs\startup.log`：启动参数、数据目录、版本、`setup` 完成、panic（含 backtrace 开关提示）。Windows 无控制台也能拿到失败原因。
- 打包后的桌面端默认 API 地址改为 `http://127.0.0.1:18080`（dev-lite 默认端口），仍可在「服务器」对话框覆盖；连不上时显示明确提示与设置入口，不出现白屏。
- 扩展启动冒烟脚本：进程存活时同时检查启动日志出现 `setup ok`；秒退时输出日志尾部。
- 文档补「打不开时怎么取证」。

## Impact

- 代码：`app/src-tauri/src/lib.rs`（启动、日志、数据目录）、`app/src/lib/endpoint.ts`（桌面默认值）、`app/src/App.vue`（连接提示）、`scripts/smoke_desktop_exe.mjs`。
- 规格：app-shell 增量；不改后端。
- 无新依赖（仅标准库 + 已有 Tauri API）。
