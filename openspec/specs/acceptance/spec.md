# acceptance Specification

## Purpose

TBD - created by archiving change add-full-chain-e2e. Update Purpose after archive.

## Requirements

### Requirement: P1 主路径有一条自动化 HTTP E2E

系统 SHALL 提供一条真实启动服务端（随机端口）的端到端测试，在**一个测试方法**内按顺序完成：建书、写文字讲述、上传照片、会话追问、记忆抽取与确认、引用优先成稿、12 主题目录、PDF 预览。

#### Scenario: 一条用例走完整条主路径

- **WHEN** 以演示用户身份调用建书接口
- **THEN** 返回 201 与书 id
- **AND** 写一条 ≥20 字的讲述返回 201，上传一张 PNG 返回 201，随后回读的字节与上传一致
- **AND** 开会话并发一条消息，回复非空且引用了讲述中的至少一个细节
- **AND** 对讲述抽取记忆，返回 pending 候选；确认其中一条后状态变为 confirmed
- **AND** 生成成稿，每段 `sourceQuote` 都是讲述原文的连续子串
- **AND** 生成目录，章节数 ≥1 且缺口为 12 减已覆盖主题数
- **AND** 渲染预览返回 `application/pdf`，页数 ≥ 封面 + 目录 + 章数，提取文本含书名、章标题与讲述片段
- **AND** 再次渲染预览，页数与提取文本与第一次一致

#### Scenario: 权限边界在链路上不被绕过

- **WHEN** 未知用户调用链路中的任一写接口
- **THEN** 返回 401 `EB-40101`
- **AND** 非成员访问他人书籍返回 404 `EB-40401`

### Requirement: 真实 LLM 冒烟可跳过但不得假通过

系统 SHALL 提供一条 `real-llm` 标签的全链冒烟测试，使用 `DEEPSEEK_API_KEY` 与 `deepseek-v4-flash` 真实调用；环境变量缺失时测试 MUST 显式 skip，不得以 stub 结果冒充真实调用。

#### Scenario: 缺少 key 时明确跳过

- **WHEN** 运行环境下没有 `DEEPSEEK_API_KEY`
- **THEN** 该测试被标记为 skipped
- **AND** 常规 `verify` 不因它失败

### Requirement: CI 构建环境具备渲染中文字体

构建流水线 SHALL 在 Linux 构建机上安装中文字体，使 PDF 预览测试不因缺字体而误报 503。

#### Scenario: CI 上预览测试不因字体失败

- **WHEN** CI 的 build job 在 Ubuntu 上运行 `./mvnw -B verify`
- **THEN** 字体包已安装，`PreviewE2ETest` 与 `FullChainE2ETest` 通过
- **AND** 本地缺少字体时仍按 `EB-50302` 明确报错
