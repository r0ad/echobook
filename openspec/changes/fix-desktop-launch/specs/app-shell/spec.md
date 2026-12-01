## ADDED Requirements

### Requirement: 桌面启动过程必须留下可读日志

应用 SHALL 在 Windows 上无论是否有控制台，都把启动信息写入 `%LOCALAPPDATA%\EchoBook\logs\startup.log`。

#### Scenario: 正常启动

- **WHEN** 用户双击启动应用
- **THEN** 日志追加一行包含时间、版本、WebView2 数据目录与 `setup ok`
- **AND** 应用窗口正常出现

#### Scenario: 启动即失败

- **WHEN** Tauri 初始化失败（权限、WebView2、资源缺失等）
- **THEN** 同一个日志文件记录 panic 信息与错误文本
- **AND** 用户可在文档指引下找到该文件并提供给维护者

### Requirement: WebView2 数据目录必须可写且有兜底

应用 SHALL 在创建窗口前确定 WebView2 用户数据目录，并保证目录可创建。

#### Scenario: 默认目录

- **WHEN** 应用在普通 Windows 用户会话启动
- **THEN** 使用 `%LOCALAPPDATA%\EchoBook\WebView2` 作为数据目录
- **AND** 日志记录实际使用的目录

#### Scenario: 默认目录不可写

- **WHEN** 默认目录无法创建或不可写
- **THEN** 应用改用 `%TEMP%\EchoBook\WebView2` 重试
- **AND** 日志记录回退原因与新目录

### Requirement: 打包后的桌面端默认可连本机后端

桌面端在没有保存过地址、也没有注入 `VITE_API_BASE_URL` 时 SHALL 默认请求 `http://127.0.0.1:18080`。

#### Scenario: 首次打开且后端在运行

- **WHEN** 用户首次打开桌面应用，本机 dev-lite 后端监听 18080
- **THEN** 书架请求成功，不出现 `Failed to fetch`

#### Scenario: 后端未运行

- **WHEN** 桌面端探测 `/api/v1/meta` 失败
- **THEN** 顶部显示可读的连接错误与「服务器」设置入口
- **AND** 不出现整页空白

### Requirement: 启动冒烟脚本必须验证日志而非只看进程

`scripts/smoke_desktop_exe.mjs` SHALL 在判定存活时同时确认启动日志包含 `setup ok`。

#### Scenario: 进程存活且日志正常

- **WHEN** exe 启动后等待 N 秒仍存活，日志出现 `setup ok`
- **THEN** 脚本 exit 0 并打印日志路径

#### Scenario: 进程秒退

- **WHEN** exe 启动后快速退出
- **THEN** 脚本 exit 1 并输出启动日志尾部
