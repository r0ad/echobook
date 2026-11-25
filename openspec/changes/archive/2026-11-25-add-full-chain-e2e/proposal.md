# proposal：add-full-chain-e2e

## Why

目标要求「一条自动化 E2E 覆盖建书 → 文字+照片 → 会话追问 → 记忆写入/确认 → 引用优先成稿 → 12 主题整理 → PDF 预览」。当前每个切片各有自己的 E2E，但没有任何一条测试真正把这八步串起来；切片之间的接口一旦漂移，现有测试仍会全绿。需要一条真实启动 server、走 HTTP 的验收测试作为 P1 的「总闸」。

## What Changes

- 新增 `FullChainE2ETest`（`eb-bootstrap`，`@SpringBootTest(RANDOM_PORT)`）：
  - 建书 → 写一条含主题关键词的讲述 → 上传一张 PNG 照片并回读校验字节 → 开会话追问并断言回复引用了原话 → 抽取记忆、确认一条 → 生成成稿并断言每段 `sourceQuote` 都在原文中 → 生成 12 主题目录并断言缺口 → 渲染 PDF 预览并断言页数/文本 → 再预览一次页数与文本一致。
  - 未知用户/非成员仍返回 401/404（最小权限断言）。
- 保留真实 LLM 冒烟：新增 `@Tag("real-llm")` 的全链变体，缺 `DEEPSEEK_API_KEY` 时 `@EnabledIfEnvironmentVariable` 跳过，不伪造通过。
- CI：构建 job 在 Ubuntu 上安装中文字体（`fonts-noto-cjk`），避免 PDF 预览测试因缺字体返回 503 误报。
- 文档：README/AGENTS/ROADMAP 的状态与测试数同步；docs/08 验收条目引用本测试。

## Impact

- 受影响 capability：`acceptance`（新增，测试即规格）。
- 代码：仅测试与 CI；预期不需要改生产代码；若链路真实断裂，按测试暴露的问题修。
- 无新运行时依赖（PDFBox 已在 test scope）。
