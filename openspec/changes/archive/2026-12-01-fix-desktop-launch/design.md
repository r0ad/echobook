## D1 · 数据目录选择放在纯函数里

`resolve_webview_dir(local_app_data, temp, override)` 返回 `(path, source)`。优先级：`ECHOBOOK_WEBVIEW_DATA_DIR` → `%LOCALAPPDATA%\EchoBook\WebView2` → `%TEMP%\EchoBook\WebView2`。目录用 `create_dir_all` 创建；失败继续回退。纯函数便于单元测试，不依赖 Tauri 运行时。

## D2 · 在 Builder 之前设置 WEBVIEW2_USER_DATA_FOLDER

WebView2 Loader 读取环境变量 `WEBVIEW2_USER_DATA_FOLDER` 决定用户数据目录；在 `tauri::Builder::default()` 之前 `std::env::set_var` 即可生效，避免改动 wry/Tauri API。不引入 `webview2-com` 依赖。

## D3 · 文件日志 + panic 钩子

日志路径 `%LOCALAPPDATA%\EchoBook\logs\startup.log`；目录不可写时退回 `%TEMP%`。写入用 `OpenOptions::append`，单行 JSON 便于排查。安装 `std::panic::set_hook` 记录 panic 文本后调用默认钩子；`RUST_BACKTRACE` 提示写进日志。日志不写用户数据（书籍、照片、Token）。

## D4 · 桌面默认 API 地址

`apiBaseUrl()` 当前顺序：localStorage → `VITE_API_BASE_URL` → `''`。改为：localStorage → `VITE_API_BASE_URL` → 若运行在 Tauri（`window.__TAURI_INTERNALS__` 存在）则 `http://127.0.0.1:18080` → `''`。浏览器开发仍走 Vite 代理的相对路径，行为不变。`resolveApiBase` 增加可选 `desktopDefault` 参数，单测覆盖。

## D5 · 连接失败提示

`App.vue` 在桌面/浏览器都做一次非阻塞探测（`probeServer`），失败时顶部 `el-alert` 显示原因与「服务器」按钮；用户保存新地址后重试。不阻断浏览本地缓存内容。

## D6 · 冒烟脚本

`smoke_desktop_exe.mjs` 增加 `--log`（默认 `%LOCALAPPDATA%\EchoBook\logs\startup.log`）与 `--require-log`：进程存活但日志没有 `setup ok` 视为 FAIL；秒退时打印日志尾部最后 20 行。DSH 沙箱 101 的 SKIP 规则保留。

## D7 · 不做什么

- 不切 WebView2 固定版本运行时（Fixed Version），避免 +100MB 安装包。
- 不做自动更新、不做崩溃上传。
- 不改后端；不改打包格式。
