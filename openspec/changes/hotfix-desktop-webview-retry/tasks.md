## 1. 修复

- [x] 1.1 多路径日志 + 重试逻辑（Rust 单测 4/4）
- [x] 1.2 `pnpm tauri build --no-bundle` 重建 exe，沙箱内验证日志落到 exe 同目录并出现 `retry with fresh webview dir`
- [x] 1.3 提交并 `--no-ff` 合并 main

## 2. 验证

- [x] 2.1 `cargo test --lib` 4 passed
- [ ] 2.2 用户在普通桌面双击新 exe，确认窗口出现（待用户）
