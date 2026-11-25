# Design — add-desktop-smoke

## D1 用 Node 脚本而不是 PowerShell

PowerShell 的 `Start-Process` 在无窗口/无交互环境会挂住；`child_process.spawn` 在 Windows、macOS、Linux 行为一致，退出码与信号都可读，也没有签名/执行策略问题。脚本用 `.mjs`，直接 `node scripts/smoke_desktop_exe.mjs`。

## D2 判据是「进程存活」，不是「窗口出现」

无头环境没有可靠窗口句柄；UI 正确性已由 Playwright 对 Web 形态覆盖。冒烟只回答一个问题：装出来的 exe 会不会一起来就崩。等 6 秒（可 `--wait-ms` 调）后 `child.exitCode === null` 即通过。

## D3 找不到产物要 SKIP + exit 2

干净检出或未构建时脚本不应假通过，也不能让合并门禁红。`SKIP:` + 2，测试与 CI 都按「未验证」处理。

## D4 结束进程要整棵进程树

Tauri 应用可能派生 WebView2 子进程；Windows 用 `taskkill /pid <pid> /T /F`，其他平台 `SIGTERM` 后 2 秒 `SIGKILL`。失败只告警，不影响已得出的结论。

## D5 不引入新依赖

只使用 Node 24 内置 `node:child_process` / `node:fs` / `node:path` / `node:process`，不装 `execa` 之类。

## D6 DSH 沙箱按 SKIP 处理（不抹掉崩溃信号）

DSH 会话派生的子进程写不进 WebView2 的用户数据目录（`%LOCALAPPDATA%\...\EBWebView`），Tauri 在 setup 阶段 panic 并以 101 退出——这与「应用真的崩了」同一个退出码。判定条件收窄为「101 且 `DSH_SESSION_ID` 存在」，输出 SKIP + 手动验证指引；其余非 0 退出仍 FAIL。这样既不把沙箱限制伪装成通过，也不把环境问题报成产品缺陷。

## 风险

- 6 秒内崩溃但退出码为 0（例如 WebView 初始化失败后正常退出）会被误判为存活？不会：只要进程退出，`exitCode` 非 null，即 FAIL。
- 杀进程失败导致脚本挂住：`kill` 带 5 秒上限，超时后直接 `process.exit(0)` 并告警。
