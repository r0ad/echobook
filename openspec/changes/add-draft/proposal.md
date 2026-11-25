# Proposal

## Why

讲述者说的是口语散句，直接印进书里读起来断续；而家庭史场景里，AI“润色”一旦编造细节就毁掉信任。成稿必须先解决“可读”，同时保证每句话都能回到原话——这一段是 E2E 主路径上「记忆确认 → 成稿 → 整理」的中间环节。

本切片先做确定性、可重复的成稿闭环（不接模型），把领域契约、版本化、出处校验与 HTTP 接口跑通；LLM 生成留到后续切片替换 Provider，不改变契约。

## What Changes

- 新增 `draft` 能力：从一条讲述生成成稿（标题 + 1–5 段），每段带逐字出处 `sourceQuote` 与 `needsConfirmation`。
- 生成走 `DraftGenerator` 端口，P1 默认 `StubDraftGenerator`（按句切分、保留原句，不创作）。
- 成稿版本化：同一讲述多次生成，`version` 递增，旧版本仍可查。
- 新增 HTTP：`POST /stories/{id}:generate-draft`、`GET /drafts/{id}`、`GET /stories/{id}/drafts`。
- 出处硬校验：段落 `sourceQuote` 必须是讲述原文的子串，否则该段丢弃；一段不剩则整次生成失败（503）。
- Flyway `V4__draft.sql` 建 `eb_draft` / `eb_draft_paragraph`。
- 文档同步：`docs/04` 数据与接口、`docs/05` 成稿能力状态、README 能力一句。

## Capabilities

### New Capabilities

- `draft`: 从讲述生成带出处、可版本化的成稿，并提供成员隔离的查询。

### Modified Capabilities

（无：`conversation` 与 `memory` 的既有 Requirement 不变。）

## Impact

- 代码：`eb-domain/draft`、`eb-application/draft`、`eb-infrastructure`（V4 + JDBC 仓储）、`eb-presentation`（`DraftController`/视图）、`eb-bootstrap`（E2E 与装配）。
- API：3 个新端点；错误码复用 `EB-40101/40401/40001`，新增 `EB-50301` 的成稿失败语义（沿用既有码，仅语义细分）。
- 依赖：无新增第三方依赖。
- 风险：P1 的 stub 成稿偏“原文重排”，可读性有限；这是有意为之——先锁出处与契约，避免 AI 编造，再接模型。
