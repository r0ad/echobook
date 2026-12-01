# Design

- D1 `log_paths()` 返回 `LOCALAPPDATA`、`TEMP`、`current_exe().parent()` 三个候选，`log_all()` 逐个追加，失败静默继续（不能因为日志写不了而影响启动）。
- D2 `run()` 用 `catch_unwind(AssertUnwindSafe(..))` 包住 `Builder::run`：Tauri 在 setup 失败时 panic，必须捕获后才能重试。
- D3 重试目录 = 首次目录的 sibling `WebView2-retry-<epoch>`；不删除旧 profile。
- D4 重试仍失败则 `exit(101)`，日志保留 `giving up after retry`。
- D5 既有的 `ECHOBOOK_WEBVIEW_DATA_DIR` 覆盖仍然优先，便于用户手动指定。
