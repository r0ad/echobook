# Fix Draft Completeness Implementation Plan

## Goal

修复模型成稿漏写/改写讲述，以及已确认成稿因目录未更新而从 PDF 预览消失的问题。

## Architecture

- 成稿边界由服务端验证：模型只返回有序原文切片，服务端取切片原文组成段落，整份无效时回退确定性完整分组器。
- 预览读路径在目录章节后追加只读虚拟章，汇集未进入最新目录的讲述；响应头与页面提示其数量。

## Tech Stack

Java 17 / Spring Boot / Jackson 3（既有）；Vue 3 / TypeScript / Element Plus（既有）。

## Spec

- `openspec/changes/fix-draft-completeness/proposal.md`
- `openspec/changes/fix-draft-completeness/specs/draft/spec.md`
- `openspec/changes/fix-draft-completeness/specs/book-render/spec.md`
- `openspec/changes/fix-draft-completeness/design.md`

## Global Constraints

不新增依赖；不修改实时 H2 数据；不自动变更目录/最终稿选择；旧成稿版本、旧草稿均保留；正文不得模型改写；一次只改当前 change 的 worktree。

## Review Focus

切片覆盖检查需按顺序且只允许空白间隙；回退覆盖全部实际字符；预览新增虚拟章不改库。

## Tasks

### 1.1 成稿完整性与回退 RED 测试

- Files: `server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/ai/LlmDraftGeneratorTest.java`、`server/eb-application/src/test/java/io/r0ad/echobook/application/draft/StubDraftGeneratorTest.java`
- Interfaces: `DraftGenerator.generate(GenerateDraftInput)`；测试替身 `ChatCompletionClient.complete`。
- TDD: 增补部分覆盖/乱序/改写正文/超过 5 段回退用例，及问候/语气应答与单字短句保留；跑目标测试确认红。

### 1.2 成稿完整性与回退 GREEN

- Files: `LlmDraftGenerator.java`、`StubDraftGenerator.java`
- Interfaces: 同上，`GeneratedDraft` 字段不变。
- TDD: 校验 quote 顺序全覆盖，从 quote 取正文，整份失败回退；修改 Stub 保留短句并跳过问候标题。跑目标测试与后端 `./mvnw -B verify`，通过后提交 `feat(draft): 1.2 完整保留原文生成成稿`。

### 2.1 预览补章 RED 测试

- Files: `server/eb-application/src/test/java/io/r0ad/echobook/application/render/PreviewServiceTest.java`、`server/eb-presentation/src/test/java/io/r0ad/echobook/presentation/api/PreviewControllerTest.java`、`app/src/lib/previewNotice.ts` 与 `app/src/lib/previewNotice.test.ts`（如需新增）
- Interfaces: `PreviewResult`、`PreviewService.render`、`POST /api/v1/books/{id}:render-preview`、前端 `api.renderPreview`。
- TDD: 新讲述未入目录仍入末尾虚拟章且旧目录/确认不变；全收录时无虚拟章/计数 0；控制器响应头；前端渲染提示规则。跑测试确认红。

### 2.2 预览补章与提示 GREEN、验收

- Files: `PreviewResult.java`、`PreviewService.java`、`PreviewController.java`、`app/src/api/types.ts`、`app/src/api/client.ts`、`app/src/views/PreviewView.vue`、相关测试。
- Interfaces: 增加 `unoutlinedStories`、响应头 `X-Preview-Unoutlined-Stories`、预览页告警与目录链接。
- TDD: 实现后跑定向测试、全后端 verify、前端测试/类型检查/构建；再在隔离实时后端验证导入新成稿后的预览与提示。通过后提交 `fix(render): 2.2 预览收录未编排讲述`。
