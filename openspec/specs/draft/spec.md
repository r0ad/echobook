# draft Specification

## Purpose

TBD - created by archiving change add-draft. Update Purpose after archive.

## Requirements

### Requirement: 成员可为自己可见的讲述生成成稿

系统 SHALL 只允许书的成员为该书下的讲述生成成稿；未知用户返回 401，非成员返回 404（不泄露资源是否存在）。

#### Scenario: 成员生成成功

- **WHEN** 书的成员对一条已保存的讲述发起生成
- **THEN** 系统返回 201 与成稿（标题、段落、版本号）
- **AND** 段落数在 1–5 之间

#### Scenario: 非成员被拒绝

- **WHEN** 不是该书成员的用户对同一讲述发起生成
- **THEN** 系统返回 404 `EB-40401`

### Requirement: 每一段都必须能回到原话

系统 SHALL 为每个成稿段落保存逐字出处 `sourceQuote`，且该出处必须在讲述原文中逐字出现；不满足的段落 MUST 被丢弃，不得以改写后的句子冒充出处。

#### Scenario: 出处逐字校验

- **WHEN** 生成器返回一段带 `sourceQuote` 的段落
- **THEN** 系统检查 `sourceQuote` 是否为讲述原文的子串
- **AND** 不在原文中的段落不进入成稿
- **AND** 成稿中每段的 `sourceQuote` 都能在原文中精确匹配

#### Scenario: 一段有效段落都没有

- **WHEN** 生成器返回的段落全部无法通过出处校验
- **THEN** 系统返回 503 `EB-50301`，不保存半成品成稿

### Requirement: 不能确认的表述必须显式标记

系统 SHALL 用 `needsConfirmation` 标出生成器无法从原文确认的段落，并在成稿正文中以 `[待确认]` 结尾提示作者核对。

#### Scenario: 待确认段落

- **WHEN** 某段落被生成器标为 `needsConfirmation = true`
- **THEN** 该段正文以 `[待确认]` 结尾
- **AND** 查询成稿时该段仍保留该标记

### Requirement: 成稿按讲述版本化，旧版本可查

系统 SHALL 为同一条讲述的每次生成分配递增版本号；旧版本 MUST NOT 被覆盖，且能按 id 查询。

#### Scenario: 连续生成两次

- **WHEN** 对同一讲述连续生成两次
- **THEN** 第二次的 `version` 等于第一次 + 1
- **AND** 两个版本都能按各自 id 查询
- **AND** 按讲述列出版本时按版本倒序

### Requirement: 成稿查询受书级权限约束

系统 SHALL 只允许成稿所属书的成员查询该成稿与版本列表；非成员返回 404。

#### Scenario: 非成员查询成稿

- **WHEN** 非成员按 id 查询成稿
- **THEN** 系统返回 404 `EB-40401`

#### Scenario: 成员查询版本列表

- **WHEN** 成员按讲述查询历史版本
- **THEN** 系统返回该讲述的全部版本（倒序）
