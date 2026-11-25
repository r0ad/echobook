# memory Specification

## Purpose

书籍记忆是「这本书里已经确认过的人、地点、事件与未解问题」的账本。它让会话不重复提问，让成稿有可核对的事实，也让家人能看见并纠正 AI 记住的内容。每条记忆都必须能点回讲述原文，未经确认的候选不得当成事实。

## Requirements

### Requirement: 只有书籍成员能抽取记忆

系统 SHALL 只允许该书成员对书内讲述触发记忆抽取；非成员返回 404 `EB-40401`，未登录/未知用户返回 401 `EB-40101`。

#### Scenario: 成员抽取成功

- **WHEN** 成员对属于该书的讲述 `POST /api/v1/stories/{storyId}:extract-memories`
- **THEN** 返回 200 与该讲述的候选记忆列表

#### Scenario: 非成员被拒绝

- **WHEN** 非成员对同一讲述触发抽取
- **THEN** 返回 404，响应码 `EB-40401`，且不写入任何记忆

### Requirement: 候选记忆必须带逐字出处

系统 SHALL 为每条候选记忆保存 `storyId` 与 `quote`；`quote` 必须是该讲述正文的连续子串（忽略首尾空白），否则该候选被丢弃而不是落库。

#### Scenario: 出处不在原文

- **WHEN** 抽取器返回的候选 `quote` 不在讲述正文中
- **THEN** 该候选不落库，接口返回的列表里也不出现

### Requirement: 候选先待确认，不能自动当事实

系统 SHALL 把新抽取的记忆状态置为 `pending`；只有 `confirmed` 记忆可用于后续会话与成稿。忽略（`dismissed`）的记忆默认不出现在列表里。

#### Scenario: 新候选为 pending

- **WHEN** 抽取到「城南电影院」这条地点记忆
- **THEN** 落库状态为 `pending`，默认列表可见但标记为待确认

### Requirement: 确认与忽略是成员动作且幂等

系统 SHALL 允许书籍成员确认或忽略一条 `pending` 记忆；重复确认/忽略返回同样的结果，不报错、不产生重复记录。

#### Scenario: 确认记忆

- **WHEN** 成员对 `pending` 记忆执行 `POST /api/v1/memories/{id}:confirm`
- **THEN** 状态变为 `confirmed`，返回 200

#### Scenario: 重复确认

- **WHEN** 成员对已 `confirmed` 的记忆再次确认
- **THEN** 返回 200，状态仍为 `confirmed`，记录数不变

### Requirement: 重复抽取不产生重复记忆

系统 SHALL 以 `storyId + type + normalizedValue` 去重；对同一讲述重复抽取时，已存在的记忆保持原状态，不新增副本。

#### Scenario: 重复抽取

- **WHEN** 对同一讲述连续抽取两次
- **THEN** 该书的记忆条数不增加，状态不变的条目保留原状态

### Requirement: 书级记忆列表可按状态过滤

系统 SHALL 提供书级记忆列表，支持 `status=pending|confirmed|dismissed` 过滤；缺省返回 `pending` 与 `confirmed`，不返回已忽略项。非成员 404。

#### Scenario: 只看已确认

- **WHEN** 成员请求 `GET /api/v1/books/{bookId}/memories?status=confirmed`
- **THEN** 只返回状态为 `confirmed` 的记忆，且每条带 `storyId`、`quote`、`type`、`value`
