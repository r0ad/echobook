# tasks：add-pdf-preview

## 1. 应用层

- [x] 1.1 预览模型与端口：`PreviewBook`/`PreviewChapter`/`PreviewStory`/`PreviewResult`/`PreviewRenderer`
  - 验证：`cd server && ./mvnw -B -pl eb-application -am test -DskipTests=false`
- [x] 1.2 `PreviewService`：成员校验、无目录 404、装配预览输入、只读
  - 验证：`./mvnw -B -pl eb-application -am test -Dtest=PreviewServiceTest`

## 2. 基础设施

- [x] 2.1 PDFBox 依赖 + `CjkFontResolver` + `PdfBoxPreviewRenderer`（封面/目录/章节/折行/分页）
  - 验证：`./mvnw -B -pl eb-infrastructure -am test -Dtest=PdfBoxPreviewRendererTest`
- [x] 2.2 Bean 装配与错误码：`EB-40402`、`EB-50302`
  - 验证：`./mvnw -B -pl eb-infrastructure -am test -DskipTests=false`

## 3. HTTP 与 E2E

- [x] 3.1 `PreviewController`（POST，PDF 头与页数）
  - 验证：`./mvnw -B -pl eb-presentation -am test -Dtest=PreviewControllerTest`
- [x] 3.2 HTTP E2E：建书 → 讲述 → 目录 → 预览 → 页数/文本断言 → 重复预览一致
  - 验证：`./mvnw -B -pl eb-bootstrap -am test -Dtest=PreviewE2ETest`

## 4. 文档与收尾

- [x] 4.1 文档同步：docs/04（端点/错误码）、docs/06（字体与预览边界）、README（测试数与能力）、ROADMAP
- [x] 4.2 全量验证：`./mvnw -B verify`、links、compose config、`openspec validate add-pdf-preview --strict`
- [x] 4.3 合并 main、删 worktree、勾选本文件
