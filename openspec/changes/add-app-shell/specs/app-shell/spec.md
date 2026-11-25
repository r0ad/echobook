# app-shell Specification

## ADDED Requirements

### Requirement: 书架能读取并创建书

Web/桌面界面 SHALL 通过 `GET /api/v1/books` 展示当前用户的全部书，并允许通过 `POST /api/v1/books` 创建新书；创建成功后书架立即出现新书。

#### Scenario: 空书架创建第一本书

- **WHEN** 用户打开界面且后端返回空列表
- **THEN** 页面显示空状态与「写第一本」入口
- **AND** 提交书名后调用建书接口，成功后跳转到该书详情并出现在书架

#### Scenario: 后端不可用

- **WHEN** 列表请求失败或超时
- **THEN** 页面显示可读错误（含错误码与 requestId），并提供重试按钮，不显示空白页

### Requirement: 讲述页能写文字并上传照片

讲述页 SHALL 调用 `POST /api/v1/books/{bookId}/stories` 保存文字讲述，调用 `POST /api/v1/books/{bookId}/assets` 上传 JPEG/PNG 照片，并在页面内展示已保存的篇目与照片。

#### Scenario: 写一段并看到它

- **WHEN** 用户输入不少于 20 字的讲述并提交
- **THEN** 页面显示「已保存」与该段文字，篇目计数加一
- **AND** 刷新后该段仍存在（来自服务端列表）

#### Scenario: 上传一张照片

- **WHEN** 用户选择一张 PNG 并上传
- **THEN** 页面显示缩略图与文件名
- **AND** 超过 10MB 或类型不符时显示 413/415 对应文案

### Requirement: 会话页能追问并显示流式回复

会话页 SHALL 创建/打开会话、发送消息，并通过 SSE 显示 `message.delta` 拼接的回复；刷新后消息仍可见。

#### Scenario: 发一条并收到回复

- **WHEN** 用户在会话输入框发送消息
- **THEN** 页面先显示用户消息，再逐段显示助手回复
- **AND** 回复完成后消息持久化，刷新页面仍能看到两条消息

#### Scenario: 达到追问上限

- **WHEN** 助手已回复 3 次后用户继续发送
- **THEN** 页面显示收尾文案且会话状态变为已结束，不再调用模型

### Requirement: 记忆可确认与忽略

记忆页 SHALL 列出候选记忆并支持确认/忽略；确认后的记忆显示为「已确认」，忽略后默认不再出现在待确认列表。

#### Scenario: 确认一条地点记忆

- **WHEN** 用户点击某条候选的「确认」
- **THEN** 该条状态变为 confirmed 且列表按筛选重新加载
- **AND** 刷新后状态保持

### Requirement: 成稿可生成、展示出处并切换版本

成稿页 SHALL 生成引用优先成稿，逐段显示正文与原文出处，并允许在版本间切换。

#### Scenario: 生成并查看旧版

- **WHEN** 用户对同一篇讲述连续生成两次
- **THEN** 页面显示 v2，并可切换到 v1
- **AND** 每段都展示可核对的原文出处

### Requirement: 目录与 PDF 预览可打开

目录页 SHALL 生成并展示 12 主题章节与缺口；预览页 SHALL 请求 PDF、显示页数，并支持下载或新窗口打开。

#### Scenario: 生成目录并预览成书

- **WHEN** 用户点击「生成目录」再点击「生成预览」
- **THEN** 页面显示章节列表、缺口数，以及「共 N 页」的 PDF 下载入口
- **AND** 下载内容以 `%PDF-` 开头

### Requirement: 桌面壳加载同一界面

Tauri 2 桌面壳 SHALL 加载与 Web 相同的构建产物，并可通过项目脚本在 Windows 上开发运行；不要求本 change 完成签名与商店分发。

#### Scenario: 桌面开发模式启动

- **WHEN** 开发者执行桌面开发命令
- **THEN** 出现应用窗口并加载书架页面，接口请求指向可配置的后端地址
