# hotfix-desktop-webview-retry

## Why

`echobook.exe` 在用户桌面双击仍然闪退。复现后确认两点：

1. 用户此前双击的是 2026-11-25 构建的旧二进制，未包含 `fix-desktop-launch` 的启动修复；重新构建后旧问题消失。
2. 新二进制在 WebView2 配置目录被占用/损坏时会以 `HRESULT 0x800700AA（请求的资源在使用中）` 失败，且日志只写 `%LOCALAPPDATA%`，一旦该目录不可写就完全无记录，用户与支持者都拿不到证据。

## What Changes

- 启动日志同时写三处：`%LOCALAPPDATA%\EchoBook\logs\startup.log`、`%TEMP%\EchoBook\logs\startup.log`、可执行文件同目录 `startup.log`，任一可写即可取证。
- WebView2 创建失败时自动重试一次，使用全新的 `WebView2-retry-<epoch>` 配置目录，避开被占用/损坏的旧 profile。
- 每次启动/重试/panic 都落日志，重试仍失败才退出 101。

## Impact

- 仅 `app/src-tauri/src/lib.rs` 与启动行为；不涉及接口、数据库与前端。
- 沙箱/受限令牌下仍可能无法创建 WebView2，但失败原因会写进可执行文件同目录日志。
