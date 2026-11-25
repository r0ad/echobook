# add-desktop-smoke — 桌面可执行文件启动冒烟

## Why

Windows NSIS/MSI 已构建，但此前尝试「双击启动」用 PowerShell 脚本时挂住，没有拿到「进程能活着启动」的证据。当前交付只能说「安装包存在」，不能说「装出来的程序能启动」。本轮补一条最小、确定性的启动冒烟：spawn 构建产物 → 等 6 秒 → 断言进程仍在 → 关闭；不依赖窗口句柄或 UI 自动化。

## What Changes

- 新增 `scripts/smoke_desktop_exe.mjs`：默认找 `app/src-tauri/target/release/echobook.exe`，`--exe <path>` 可覆盖，`--wait-ms` 可调；启动失败/6 秒内退出 → 非 0；找不到 exe → `SKIP:` + exit 2（不假通过）。
- 新增 `scripts/tests/desktop_smoke_test.sh`：缺 exe 时断言 SKIP + exit 2；存在 exe 时断言 OK。
- `app/README.md` 增「启动冒烟」一节；根 README 状态补一句。
- 不涉及产品代码；不新增依赖（Node 内置 child_process）。

## Impact

- capability：`app-shell`。
- 验证边界：只证明进程存活，不证明渲染正确；UI 正确性仍由 Playwright 全链覆盖（Web 形态）。
