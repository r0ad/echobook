# Design

## Context

事实校验必须纯本地确定性、可回溯旧版本，并与现有修订链（乐观锁 + 整笔校验）及最终稿确认/预览链路衔接。跨多个子系统：领域抽取策略、JDBC 持久化、API 与应用层服务、前端成稿页。

## Decisions

### 1. 领域策略 `FactChecker`（纯函数，零依赖）

- 从段正文抽取：`number`（阿拉伯数字/中文数字 + 量词或年份）、`year`/`date`、`person`（姓名/称谓模式）、`place`（地名后缀模式）、`organization`（机构后缀模式）。模式保持保守，避免把普通名词误报为事实；所有抽取结果去重保序。
- 判定：把值规范化（全角数字、阿拉伯与常见中文数字、`年` 等）后在同一篇讲述原文中查找字面或规范化依据；找到为 `supported`，否则 `unsupported`。证据取原文中包含该值的短片段（截断到固定长度）。
- 输出 `ExtractedFact(type,value,status,evidence)`，领域层不依赖 Spring/AI。
- 局限：`supported` 仅表示字面有据，不等于事实为真；抽取器漏检的风险通过「段落级 `verificationStatus`」与修订/最终稿门禁兜底。

### 2. 持久化模型（新迁移 `V8__draft_fact_check.sql`）

- `eb_draft_fact(id VARCHAR36 PK, draft_id, paragraph_id, fact_order INT, fact_type VARCHAR24, fact_value VARCHAR256, status VARCHAR16, evidence VARCHAR512, resolution VARCHAR16 NULL, resolved_by VARCHAR64 NULL, resolved_at TIMESTAMP NULL)`，索引 `(draft_id, paragraph_id, fact_order)`。
- `eb_draft_paragraph` 新增 `verification_status VARCHAR16 NOT NULL DEFAULT 'unverified'`。
- 旧版本事实行永不更新/删除；处置动作产生的新版本复制未变段落的结果并为 `confirm` 记录 `resolution='confirmed'`；旧版行保持 `unverified`。待处理数 = 该版 `status='unverified' AND resolution IS NULL`（或 `resolution='pending'`）的数量。

### 3. 生成/修订

- `DraftService` 生成时对保留的每段调用 `FactChecker.check(text, story.content())`，段落 `verificationStatus` 初值：若讲述原文包含段落全部正文则 `verified`（纯摘录），否则 `unverified`；事实默认 `unverified`（待作者确认），`supported/unsupported` 只是引用依据。生成响应附带事实与待处理数，不因 unsupported 拒绝。
- 修订时沿用 `DraftParagraph.of` 与现有逐字校验；正文和出处都未变且基版段落已 `verified` 才保留 `verified`，其他新段落 `unverified` 并重新抽取事实。
- `correct`/`remove` 复用同一修订校验与 `trySave`：把目标段正文替换给定文本（保留原出处并校验逐字包含）或移除该段；删除后至少保留 1 段，否则拒绝。新版本重新抽取事实，全部新事实为 `unverified`（作者需逐条确认），从而保证门禁不能被绕过。
- `confirm`：生成新版本，按段落/序号复制旧版本段落与事实，仅把目标事实的 `resolution` 置 `confirmed`、`resolved_by/at` 填充；`needsConfirmation` 与 `sourceQuote` 不变；版本号 +1。无可处理事实或已处理时返回校验错误。

### 4. API

- `GET /api/v1/drafts/{draftId}/facts` → `{ draftId, version, pendingCount, paragraphs:[{paragraphId, orderNo, text, verificationStatus, facts:[{id,type,value,status,evidence,resolution}]}] }`。
- `POST /api/v1/drafts/{draftId}:resolve-fact` body `{factId, action:"confirm"|"correct"|"remove", correctedText?, baseVersion}` → 返回与成稿详情相同的 `DraftView`。`correct` 必填 `correctedText`；`remove` 忽略 `correctedText`。baseVersion 缺失或过期 → 版本冲突。
- `DraftView` 增加 `paragraphs[].verificationStatus`、`paragraphs[].facts`、`pendingFacts`、`checkedFacts`、`factCheckSummary`；`DraftVersionView` 增加 `pendingFacts`。响应结构向后兼容（字段新增）。
- 权限：`DraftService` 复用 `requireMember`；非成员 404，未知用户 401。找不到草稿/事实、事实与草稿不匹配 → 404 或校验错误，不跨书。
- 错误码：新增 `EB-40904`（`FACT_UNVERIFIED_PENDING`，HTTP 409）。确认最终稿与 PDF 预览检查未处理数，有则抛带清单摘要的 409。

### 5. 最终稿与预览门禁

- `FinalSelectionService.confirm`：当 `source==DRAFT` 且草稿存在未处理事实时抛 `EB-40904`，不追加确认记录，保持幂等逻辑之前先校验目标草稿。
- `PreviewService`：调用 `resolveForPreview` 后若 `ResolvedFinal` 标明未处理事实（新增 `pendingFacts`）且来源为 DRAFT，抛 `EB-40904`；`FinalSource.ORIGINAL` 不检查。

### 6. 前端

- `types.ts` 增加 `DraftFact`、事实响应类型与 `EB-40904` 处理；`draft.ts` 增加 `getDraftFacts`、`resolveDraftFact`。
- `DraftView.vue`：每段显示校验徽标（已核对 / 待核对）与事实列表，`unsupported` 高亮；每条未处理事实有「确认无误」「更正正文」「删除该段」操作；更正用内联编辑框；删除需确认；操作带 `draft.version`，成功后把返回的新版本替换当前版本并刷新版本列表，提示「已生成新版本，尚未入书」。成稿头部显示待核对统计；`pendingFacts > 0` 时禁用「确认入书」并显示原因；勾选框不能覆盖事实门禁。

## Risks

- 抽取规则保守/有限：接受漏检，不误将正常叙述当疑点；测试覆盖典型正反例。
- 处置是否产生新版本：选择每次 confirm/correct/remove 都追加版本，确保旧版本与旧事实不可变、审计可追溯；代价是版本条数增多，但满足版本化与不覆盖约束。
- 旧库迁移默认 `unverified` 会让历史已确认最终稿出现未处理事实：符合「未处理即阻止预览」，作者回到成稿页逐条处理即可。

## Migration

- 新迁移 V8 增加表与列，Flyway 自动执行；旧测试与旧版本查询兼容默认值。
- 无新依赖、无外部服务、不修改现有规格主文件。
