# add-pdf-preview

## Why

目录生成后，用户只能看到 JSON 里的章节与缺口，无法判断"这本书印出来是什么样"。目标端到端主路径的最后一段就是 PDF 预览：把书名、目录、章节与讲述正文排成分页文件，让作者在付印前先看到版式与体量。

## What Changes

- 新增"生成预览 PDF"能力：按最新目录版本，把封面、目录、各章讲述正文渲染为分页 PDF，直接返回字节流。
- 只在目录已生成时可预览；无目录给出明确提示，不自动编目录。
- 渲染是只读操作：不改书、不改目录、不产生版本。
- 响应带页数与文件名，便于客户端展示和再次下载。
- P1 使用 PDFBox + 可配置 CJK 字体；字体缺失时明确报错，不输出乱码或空白页。

## Impact

- Affected specs: `book-render`（新增）
- Affected code: `eb-application`（预览端口/服务）、`eb-infrastructure`（PDFBox 渲染器、字体解析）、`eb-presentation`（1 个端点）、`eb-bootstrap`（HTTP E2E）
- 依赖：Apache PDFBox 3.x（Apache-2.0），无 AGPL 组件
- 文档：docs/04、docs/06、README、ROADMAP
