# conversation Specification

## Purpose

`conversation` 让一本书具备「会问」的能力：为讲述者开会话、逐条追加讲述、由模型基于最近内容生成下一条追问，并把每一条消息按只追加的方式保存，供后续记忆抽取、成稿与整理复用。

## Requirements

### Requirement: 只有书成员可以开会话

系统 SHALL 允许书的成员为该书创建会话，并拒绝非成员访问；会话必须记录所属书、讲述者（可选）与当前状态。

#### Scenario: 成员开会话成功

- **WHEN** 成员对存在的书 `POST /api/v1/books/{bookId}/conversations`
- **THEN** 返回 200，`data.id` 非空，`data.bookId` 等于请求的书，`data.state` 为 `idle`
- **AND** 返回的信封包含非空 `requestId`

#### Scenario: 非成员开会话被拒

- **WHEN** 非成员用户对同一本书 `POST /api/v1/books/{bookId}/conversations`
- **THEN** 返回 404，`code` 为 `EB-40401`，不泄露书是否存在

#### Scenario: 不存在的书

- **WHEN** 成员对一个不存在的书 `POST /api/v1/books/{bookId}/conversations`
- **THEN** 返回 404，`code` 为 `EB-40401`

### Requirement: 会话消息只追加且带轮次

系统 SHALL 把用户消息与助手消息保存为独立、只追加的记录，二者共享同一个 `turnId`；不提供修改或删除已保存消息的接口。

#### Scenario: 发送消息并收到追问

- **WHEN** 成员向自己的会话 `POST /api/v1/conversations/{id}/messages`，`content` 为 20–2000 字
- **THEN** 返回 200，`data.turnId` 非空，`data.userMessage.role` 为 `user`
- **AND** `data.reply.role` 为 `assistant`，`data.reply.content` 非空
- **AND** 再次 `GET /api/v1/conversations/{id}` 能看到这两条消息，顺序为先 user 后 assistant

#### Scenario: 空消息被拒

- **WHEN** 成员发送 `content` 为空或全空白的消息
- **THEN** 返回 400，`code` 为 `EB-40001`

#### Scenario: 超长消息被拒

- **WHEN** 成员发送超过 2000 字的消息
- **THEN** 返回 400，`code` 为 `EB-40001`

### Requirement: 每个会话的追问有上限

系统 SHALL 限制单个会话最多生成 3 条助手追问（可通过配置调整）。达到上限后，系统 SHALL 返回一条收尾消息并把会话状态置为 `finished`，不得继续生成新追问。

#### Scenario: 达到追问上限后收尾

- **WHEN** 成员在同一会话中连续发送第 4 条消息
- **THEN** 返回 200，`data.reply.content` 为收尾文案（包含「今天先到这」或配置的收尾短语）
- **AND** `GET /api/v1/conversations/{id}` 的 `state` 为 `finished`
- **AND** 该会话的助手消息总数不超过 3

### Requirement: 追问优先引用最近讲述里的细节

系统 SHALL 让追问引用最近一次讲述中的具体内容（至少连续 2 个字符的原文片段），或在无法引用时返回明确的通用提示；系统 MUST NOT 编造讲述中不存在的人名、数字、事件或对话。

#### Scenario: 有讲述可引用

- **WHEN** 成员先写入一段包含「城南电影院」的讲述，再开会话并发送消息
- **THEN** 助手回复包含「城南电影院」这一原文片段，或包含通用提示标记 `[通用提示]`

#### Scenario: 无讲述时不编造

- **WHEN** 该书还没有任何讲述，成员开会话并发送第一条消息
- **THEN** 助手回复不包含具体人名、年份或地点断言，只询问可从何讲起

### Requirement: 会话支持流式返回

系统 SHALL 提供 SSE 端点，按顺序推送 `conversation.state`、`message.delta`（可多条）、`message.done` 事件；流必须以 `message.done` 结束，不得静默断开。

#### Scenario: 流式接收追问

- **WHEN** 成员 `GET /api/v1/conversations/{id}/stream`（`Accept: text/event-stream`）
- **THEN** 响应 `Content-Type` 以 `text/event-stream` 开头
- **AND** 事件序列以 `conversation.state` 开始、以 `message.done` 结束
- **AND** 拼接所有 `message.delta` 的 `data.text` 后非空

#### Scenario: 流结束即关闭

- **WHEN** 客户端读取到 `message.done`
- **THEN** 服务端在 5 秒内关闭连接，不保持挂起

### Requirement: 会话可以暂停并继续

系统 SHALL 支持把会话置为 `paused` 并记录最后一条消息；暂停后仍可继续发送消息。

#### Scenario: 暂停后继续

- **WHEN** 成员 `POST /api/v1/conversations/{id}:pause`
- **THEN** 返回 200，`data.state` 为 `paused`，`data.lastTurnId` 非空
- **AND** 之后再次发送消息仍返回 200，且 `state` 回到 `idle`

### Requirement: 模型不可用时降级不阻塞

系统 SHALL 在模型调用失败或未配置密钥时返回确定性降级回复，并保持消息已保存；不得向客户端抛出 5xx。

#### Scenario: 模型超时

- **WHEN** 配置的模型端点不可达或超时，成员发送消息
- **THEN** 返回 200，`data.reply.content` 以 `[降级]` 开头
- **AND** 用户消息与降级回复都已保存

### Requirement: 真实模型冒烟可独立执行

系统 SHALL 提供一条默认跳过的真实模型冒烟测试：当环境变量 `DEEPSEEK_API_KEY` 存在时，使用 `deepseek-v4-flash` 完成一次真实追问；不存在时测试标记为 skipped 并在报告里说明原因，不得伪装通过。

#### Scenario: 有密钥时真实调用

- **WHEN** `DEEPSEEK_API_KEY` 存在且显式开启 `-Dgroups=real-llm`
- **THEN** 测试向真实端点发送一次请求并断言返回非空 assistant 文本
