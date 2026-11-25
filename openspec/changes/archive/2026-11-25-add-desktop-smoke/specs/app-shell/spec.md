# app-shell — 桌面启动冒烟

## ADDED Requirements

### Requirement: 桌面可执行文件可启动并保持存活

系统 SHALL 提供 `scripts/smoke_desktop_exe.mjs`，启动已构建的 Tauri 可执行文件，等待至少 5 秒并断言进程未退出。

#### Scenario: 构建产物可启动

- **WHEN** 存在构建产物并运行 `node scripts/smoke_desktop_exe.mjs`
- **THEN** 脚本启动该进程，等待 6 秒后确认仍在运行，输出 `OK: desktop process alive`，随后关闭进程
- **AND** 退出码为 0

#### Scenario: 进程启动即崩溃

- **WHEN** 启动的进程在等待期内以非 0 退出
- **THEN** 脚本输出 `FAIL:` 与退出码/信号，非 0 退出

#### Scenario: 没有构建产物

- **WHEN** 找不到可执行文件且未通过 `--exe` 指定
- **THEN** 脚本输出 `SKIP: desktop executable not found` 并以 2 退出，不算通过

#### Scenario: 在无法创建 WebView2 数据目录的沙箱中运行

- **WHEN** 进程以 101 退出且环境变量 `DSH_SESSION_ID` 存在
- **THEN** 脚本输出 `SKIP: running inside DSH sandbox`，提示到普通终端或双击验证，并以 2 退出
- **AND** 其他退出码仍按崩溃处理，不降级为 SKIP
