# 技术设计

## 完整成稿

- `LlmDraftGenerator` 的提示词要求每段 `sourceQuote` 必须是原文连续片段，所有段按顺序覆盖原文全部非空白字符，最多 5 段，禁止输出更短摘要。提示词只提高模型一次通过率；正确性由服务端判定。
- 解析响应后不采用 `text` 作为正文。逐段在原文中从游标查找 `sourceQuote.strip()`；段间只允许空白，首段前与末段后也只允许空白。任一缺失、乱序、重复、超段数或不覆盖则整份回退 `StubDraftGenerator`。正文取原文片段本身，保留原有换行与用字；模型标记的待核对仍按原契约在末尾加一个 `[待确认]`。
- `StubDraftGenerator` 从现有分句逻辑出发：所有去除句界后非空的句子都保留（`stripEnd(raw).length() > 0`），分组固定最多 5 组并覆盖所有句；标题跳过纯问候语，若没有其他句子则固定标题。无需新依赖。

## 预览补全与提示

- `PreviewService` 已先解析全书讲述的生效最终稿。构造目录章节后记录被引用的 `storyId`；按 `stories.findByBookId` 顺序收集未引用篇目，非空时追加虚拟章（主题显示「待整理」，标题「尚未编入目录」）。
- `PreviewResult` 增加 `unoutlinedStories` 计数并保留三参/两参兼容构造器，避免无关调用点失效。`PreviewController` 增加 `X-Preview-Unoutlined-Stories` 响应头；PDF 布局器不需改动。
- 前端 `types.ts` 增字段，`client.renderPreview` 读取响应头，`PreviewView.vue` 显示警示与去目录的链接，重新生成前清零提示。`FinalSelectionService` / `DraftService` / 表结构不改。

## 取舍与风险

- 选“整份回退”而非逐段去改写：局部拼接容易缺口或错序，确定性成稿已能逐字覆盖全文。
- 选“虚拟章只读补充”而非自动重新生成目录：保持预览只读；同时用响应头与页面提示说明尚未进入正式章节。
- 已知边界：纯标点或纯空白片段不会形成正文；模型标题仍为摘要性短标题，不要求逐字出自原文。
