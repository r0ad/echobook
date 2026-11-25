# 设计：add-pdf-preview

## 上下文

- 依据：`docs/06-成书与印刷生产.md`（成品 170×240mm、版心、正文 10.5pt/17pt）、`docs/14`（书结构：封面/目录/章/篇）。
- 现有：`OutlineService.get` 能读最新目录；`StoryRepository.findByBookId`；`BookService.requireMember`；PDFBox 未引入。
- 目标 E2E 的最后一段：预览 PDF 必须能自动断言。

## 决策

### D1 预览端口放在 application

`io.r0ad.echobook.application.render.PreviewRenderer` 定义 `PreviewResult render(PreviewBook book)`，返回 `byte[] pdf` 与 `int pages`。理由：domain 不依赖 PDF 库；application 只依赖自己的输入 record，infrastructure 用 PDFBox 实现。

### D2 输入结构

`PreviewBook(title, subtitle, dedication, chapters)`；`PreviewChapter(themeLabel, title, stories)`；`PreviewStory(title, body, photoCount)`。正文取讲述原文；标题取首句前 24 字（空则「一段往事」）。照片数本轮只作为排版留白提示，不嵌入图片（图片渲染下一片）。

### D3 版式与分页

- 页面 170×240mm（`PDRectangle(481.89f, 680.31f)`）。
- 版心：上 20mm、下 22mm、内 22mm、外 18mm。
- 封面：书名 26pt 居中、副标题 14pt、底部「预览版」9pt。
- 目录：章标题 + 起始页；章标题 14pt，条目 10.5pt。
- 正文：10.5pt、行距 17pt；章从新页开始；篇标题 12pt，篇间空 12pt。
- 分页用「累计行高 + 可用高度」判断；段落按字符宽度逐字折行（CJK 逐字、ASCII 按词）。

### D4 字体解析

`CjkFontResolver` 顺序：`echobook.render.font-path` → 环境变量 `ECHOBOOK_RENDER_FONT_PATH` → Windows（msyh.ttc / simhei.ttf / simsun.ttc）→ Linux（Noto CJK / wqy-microhei）。TTC 用 `TrueTypeCollection` 取第一个可加载字体。找不到→`BusinessException(SERVICE_UNAVAILABLE_FONT, "预览需要中文字体…")`（`EB-50302`）。不把字体文件提交进仓库；部署文档写明安装 Noto CJK 或配置路径。

### D5 接口与错误

- `POST /api/v1/books/{bookId}:render-preview` → 200，`application/pdf`，`Content-Disposition: attachment; filename="preview-<bookId>.pdf"`，`X-Preview-Pages`。
- 无目录：`404 EB-40402`「先生成目录，再预览」；非成员：`404 EB-40401`；未知用户：`401 EB-40101`；字体缺失：`503 EB-50302`。
- 新错误码 `PREVIEW_REQUIRES_OUTLINE("EB-40402")`、`SERVICE_UNAVAILABLE_FONT("EB-50302")`。

### D6 测试策略

- 应用层：`PreviewServiceTest` 用 fake renderer 验证成员校验、无目录 404、输入装配（章/篇/正文）、只读。
- 基础设施：`PdfBoxPreviewRendererTest` 渲染两章样例，用 PDFBox 读回页数与文本，断言书名/章名/原文。
- Web：`PreviewControllerTest` standalone，断言 200/头/字节前缀，404 分支。
- E2E：建书 → 3 主题讲述 → 生成目录 → 预览 → 断言 `%PDF-`、页数 ≥5、文本含书名与一条原文 → 重复预览页数一致。

## 风险

- 字体依赖宿主环境：CI 需装 Noto CJK 或设 `ECHOBOOK_RENDER_FONT_PATH`；本轮在 Windows 用系统字体跑通，文档注明。
- 逐字折行对英文单词可能断词：P1 接受，英文内容少。
- 图片未嵌入：预览页数与最终印刷页数会有差；文档标注「预览为文字版式」。
