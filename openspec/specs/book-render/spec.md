# book-render Specification

## Purpose

TBD - created by archiving change add-pdf-preview. Update Purpose after archive.

## Requirements

### Requirement: 成员才能生成预览

系统 SHALL 只允许书成员生成预览；未知用户返回 401，非成员返回 404，且不泄露书是否存在。

#### Scenario: 非成员请求

- **WHEN** 用户不是该书成员，请求生成预览
- **THEN** 返回 404，错误码 `EB-40401`
- **AND** 响应体不是 PDF

### Requirement: 没有目录时不生成预览

系统 SHALL 在目录尚未生成时拒绝预览，并提示先生成目录。

#### Scenario: 空目录

- **WHEN** 书里还没有任何目录版本，请求生成预览
- **THEN** 返回 404，错误码 `EB-40402`
- **AND** 不创建目录，也不返回空 PDF

### Requirement: 返回可分页的 PDF

系统 SHALL 返回 `application/pdf` 字节流，文件以 `%PDF-` 开头，并带 `Content-Disposition` 文件名与 `X-Preview-Pages` 页数头。

#### Scenario: 正常预览

- **WHEN** 成员对已有目录的书请求预览
- **THEN** 状态码 200，`Content-Type: application/pdf`
- **AND** 响应体以 `%PDF-` 开头，`X-Preview-Pages` 为正整数

### Requirement: 封面、目录与章节结构

系统 SHALL 在 PDF 中先输出封面（书名），再输出目录（章节名），随后每个章节从新页开始输出该章讲述；篇目正文取自讲述原文。

#### Scenario: 章节分页

- **WHEN** 一本书有 3 个非空主题章节，请求预览
- **THEN** 页数至少为 5（封面 + 目录 + 3 章）
- **AND** 提取 PDF 文本时能看到书名、章节名与至少一条讲述原文

### Requirement: 字体缺失时明确失败

系统 SHALL 在找不到可用中文字体时返回可读错误，而不是输出乱码或空白页面。

#### Scenario: 没有字体

- **WHEN** 渲染环境没有配置中文字体，请求预览
- **THEN** 返回 503，错误码 `EB-50302`
- **AND** 错误信息说明需要配置字体

### Requirement: 预览是只读且确定性的

系统 SHALL 保证预览不修改书籍、目录或讲述数据；相同输入重复预览得到相同页数与相同正文。

#### Scenario: 重复预览

- **WHEN** 同一本书连续请求两次预览
- **THEN** 两次页数相同，提取文本相同
- **AND** 目录版本号不变化
