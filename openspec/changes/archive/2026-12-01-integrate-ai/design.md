# 设计：真实 AI 接入与降级

## 结论

在 `eb-infrastructure` 增加一个很薄的 OpenAI 兼容客户端和三个 LLM 适配器，继续实现既有
领域端口（`ReplyGenerator` / `DraftGenerator` / `MemoryExtractor`）。领域与 HTTP 契约不变，
上层只感知「产出是否带出处」，不感知供应商。

## 结构

```text
domain ports（不变）
  ReplyGenerator / DraftGenerator / MemoryExtractor

application（不变）
  ConversationService / DraftService / MemoryService 的 quote 校验保留

infrastructure.ai（新增/替换）
  ChatCompletionClient          接口：complete(system, user, maxTokens, temperature)
  OpenAiChatCompletionClient    RestClient + JdkClientHttpRequestFactory，超时/错误 → AiUnavailableException
  LlmReplyGenerator             实现 ReplyGenerator；异常 → StubReplyGenerator 的降级文案
  LlmDraftGenerator             实现 DraftGenerator；JSON 解析 + quote 子串校验 + 失败回退 Stub
  LlmMemoryExtractor            实现 MemoryExtractor；JSON 解析 + quote 子串校验 + 失败回退规则
  AiProperties                  沿用；新增 maxTokens（默认 600）
```

## 决策

- **D1 客户端统一走 `ChatCompletionClient`**，不直接依赖 `RestClient` 到各生成器：
  超时/HTTP/空回复只在一处处理，便于用 fake 做单测。因为三处各写一遍会把降级行为写歪。
- **D2 生成器放 infrastructure 而非 application**：JSON 解析是供应商格式细节，application 保持
  「无 Jackson、无网络」；端口语义不变。
- **D3 追问失败回退 `[降级]`，成稿失败回退 Stub，记忆失败回退规则**：三者的用户可见代价不同——
  追问可以明示降级；成稿不能让用户拿到半截空稿；记忆是后台能力，静默回退即可。
- **D4 quote 校验保留在服务层**，不只在生成器里做：模型输出与服务层校验是两道闸，防止以后
  换实现时把校验一起换掉。
- **D5 一次调用、非流式**：现有 SSE 是「回放已生成回复」，token 级流式留到 P2；先把内容正确性
  和降级闭环做出来。
- **D6 冒烟测试单独类**：类级 `properties` 引用 `${DEEPSEEK_API_KEY}` 会让常规 verify 因缺变量
  失败，因此 `@EnabledIfEnvironmentVariable` + 从根 `.env` 读取（测试内加载，不写日志）。
- **D7 提示词版本化**：追问/成稿/记忆的 system prompt 常量集中放置并带版本注释，便于回归对比。

## 提示词契约

- 追问：只问一个问题，≤40 字，引用具体细节，不问「为什么/感受」，不编造。
- 成稿：只整理不创作；输出 JSON：
  `{"title": "...", "paragraphs": [{"text": "...", "sourceQuote": "...", "needsConfirmation": false}]}`
  `sourceQuote` 必须是讲述原文连续子串；不确定的内容 `needsConfirmation=true` 且 text 以 `[待确认]` 结尾。
- 记忆：输出 JSON：
  `{"memories": [{"type": "PERSON|PLACE|EVENT|QUESTION", "value": "...", "quote": "..."}]}`
  quote 必须逐字来自原文；宁少勿错。

## 风险

- 模型返回 JSON 带 markdown 代码块 → 解析前剥 ```json 围栏。
- 模型在 quote 里做「省略号改写」→ 校验失败即丢弃，属于预期。
- 真实冒烟依赖外网与额度 → 只作为手动/专门命令，不进入默认 CI。
- 超时设 8s（沿用），长文成稿可能偏紧 → 成稿调用单独使用 `ai.draft-timeout`（默认 20s）。

## 验证

- 单测：fake 客户端覆盖成功、超时、坏 JSON、quote 不在原文、全坏回退。
- 集成：`AiIntegrationTest` 用 fake 客户端装配三个服务，验证降级与出处规则（不联网）。
- 冒烟：`RealLlmAiE2ETest`（带 `real-llm` tag）真实调用三条链路。
- 回归：`mvnw -B verify`、`pnpm test/build`、既有 Playwright 全链（无 key → 确定性实现）。
