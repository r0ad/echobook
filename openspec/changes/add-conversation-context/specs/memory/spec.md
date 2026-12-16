## ADDED Requirements

### Requirement: 确认记忆进入会话上下文

系统 SHALL 在生成会话追问前，仅使用当前书的 `confirmed` 记忆组装上下文；`pending`、`dismissed` 以及其他书的记忆 MUST NOT 进入提示词。上下文最多包含 20 条记忆，每条 SHALL 带记忆类型、内容与来源讲述标识；当前输入命中记忆内容或原文时相关条目排在前面，同等相关度按更新时间倒序并以 id 兜底。

#### Scenario: 确认记忆被注入

- **WHEN** 当前书有一条 `confirmed` 的「城南电影院」地点记忆，且用户本轮消息提到「电影院」
- **THEN** 传递给追问生成器的提示包含该记忆的类型、内容、来源 `storyId` 与原文引用，且位于其他确认记忆之前

#### Scenario: 未确认与跨书记忆不注入

- **WHEN** 当前书有 `pending` 与 `dismissed` 记忆，另一本书有 `confirmed` 记忆
- **THEN** 生成的提示中不包含这三类记忆中的任何一条

#### Scenario: 上下文最多二十条

- **WHEN** 当前书有 25 条 `confirmed` 记忆
- **THEN** 注入提示的确认记忆不超过 20 条

#### Scenario: 记忆读取失败不阻塞会话

- **WHEN** 读取确认记忆时发生运行时异常
- **THEN** 会话退化为空记忆上下文继续生成并保存回复，不向用户抛出仓储异常
