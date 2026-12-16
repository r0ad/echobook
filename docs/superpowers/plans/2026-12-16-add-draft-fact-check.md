# add-draft-fact-check 执行计划

## Goal

为成稿段落增加确定性事实校验、逐条处置（只追加版本）以及最终稿确认/PDF 预览门禁，并在成稿页提供事实核对体验。

## Architecture

纯领域 `FactChecker` 负责抽取与原文依据判定；`DraftService` 在生成/修订/处置时生成新版本并把事实持久化到 JDBC；`FinalSelectionService` 与预览服务在确认/出 PDF 前检查未处理事实；Vue 成稿页展示并操作。

## Tech Stack

Java 17、Spring Boot、JdbcTemplate、Flyway、PostgreSQL/MySQL 兼容 SQL（测试用 H2/MySQL mode）；Vue 3、TypeScript、Element Plus、Vitest。

## Spec

- `openspec/changes/add-draft-fact-check/proposal.md`
- `openspec/changes/add-draft-fact-check/specs/fact-check/spec.md`
- `openspec/changes/add-draft-fact-check/specs/draft/spec.md`
- `openspec/changes/add-draft-fact-check/specs/book-render/spec.md`
- `openspec/changes/add-draft-fact-check/design.md`

## Global Constraints

不新增依赖；不改 `openspec/specs/**`；每个任务先失败测试后实现并提交；不把 `supported` 说成客观已证实；每次 confirm/correct/remove 都生成新版本。

## Review Focus

旧版本及其事实不可变；baseVersion 冲突不落盘；逐字出处仍全量校验；未处理事实不可绕过确认与预览；非成员 404；删除不能使成稿为空。

## Tasks

1. **1.1 领域事实校验**：Files `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/FactChecker.java`、`ExtractedFact.java`（及枚举）；Test `FactCheckerTest.java`。RED: `mvnw -pl eb-domain -am test -Dtest=FactCheckerTest` 失败。GREEN: 同命令通过。Commit。
2. **2.1 持久化与查询**：Files `V8__draft_fact_check.sql`、`JdbcDraftRepository.java`、领域 `DraftParagraph.java`、`DraftWithParagraphs.java`、`DraftRepository.java`、`DraftService.java`；Tests `DraftServiceTest.java`（或等价应用测试）。RED→GREEN `mvnw -pl eb-application,eb-infrastructure -am test`。Commit。
3. **2.2 查询接口**：Files `DraftController.java`、`Views.java`；Tests API 测试。RED→GREEN。Commit。
4. **3.1 逐条处置**：Files `DraftService.java`、`DraftRepository.java`、`JdbcDraftRepository.java`；Tests 应用测试。RED→GREEN。Commit。
5. **3.2 处置接口**：Files `DraftController.java`、`Views.java`；Tests API 测试。RED→GREEN。Commit。
6. **4.1 门禁**：Files `FinalSelectionService.java`、`ResolvedFinal.java`、预览服务类、错误映射；Tests `FinalSelectionServiceTest.java`、预览测试。RED→GREEN。Commit。
7. **5.1 前端**：Files `app/.../types.ts`、`draft.ts`、`DraftView.vue`；Tests Vitest。RED→GREEN `pnpm test`、`pnpm build`。Commit。
8. **5.2 文档与验证**：README/ROADMAP；全量 Maven、前端、链接与 openspec 检查。Commit。
