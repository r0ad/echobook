## ADDED Requirements

### Requirement: 启动失败必须可取证

系统 SHALL 在启动时把 `startup begin`、WebView2 目录、启动结果与 panic 写入至少一个可读日志文件，优先级为 `LOCALAPPDATA`、`TEMP`、可执行文件同目录。

#### Scenario: LOCALAPPDATA 不可写

- **WHEN** 进程无权写 `%LOCALAPPDATA%\EchoBook\logs`
- **THEN** 同一批日志仍写入可执行文件同目录的 `startup.log`
- **AND** 用户可把该文件交给支持者定位

### Requirement: WebView2 配置目录被占用时自动重试

系统 SHALL 在 WebView2 创建失败时使用新的 `WebView2-retry-<epoch>` 目录重试一次。

#### Scenario: 旧 profile 被占用

- **WHEN** 首次启动因 `0x800700AA` 失败
- **THEN** 系统换用新目录再启动一次
- **AND** 两次尝试都写入 `launch attempt=` 日志
