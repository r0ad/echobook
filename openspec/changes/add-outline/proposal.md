# add-outline

## Why

讲述积累到十几段后，用户看到的是按时间排列的散稿：不知道先讲哪段、缺了哪个主题，也没法判断离"一本书"还差多少。整理必须先把散段放进 12 主题，才能谈卷章、缺口和页数。

## What Changes

- 新增"生成目录"能力：把一本书里的讲述按 12 主题归类，生成确定性的章节草案（每个非空主题一章，章内按讲述时间排序）。
- 新增"读目录"能力：按版本读取章节、每章篇目与缺口清单。
- 目录版本化：每次生成 +1 版，旧版可查；不覆盖、不改讲述原文。
- P1 使用确定性关键词归类（单主题），LLM 归类与多标签留到后续切片。
- 生成在事务内完成：失败不留下半个版本。

## Impact

- Affected specs: `organization`（新增）
- Affected code: `eb-domain`（主题/目录模型与端口）、`eb-application`（归类器、目录服务）、`eb-infrastructure`（V5 迁移 + JDBC 仓储 + Bean）、`eb-presentation`（2 个端点）、`eb-bootstrap`（HTTP E2E）
- 文档：`docs/14`、`docs/04`、`README`、`ROADMAP`
- 无新依赖；不改变讲述/会话/记忆/成稿的既有行为
