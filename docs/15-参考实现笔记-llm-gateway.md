# 15 · 参考实现笔记：llm-gateway

> **这份文档是什么**：把参考项目 **llm-gateway** 里对本项目有用的设计、参数与踩坑，搬到本仓库里，读这一篇就够了。
> **不是什么**：不是依赖说明，不是代码移植清单，也不是对它整体的评价。本项目**不引入它的任何模块、协议或运行时**。
> **引用规则**：后文只写项目名 `llm-gateway`，不写仓库路径；需要引用时以「llm-gateway 的做法」表述。所有代码在本项目内独立实现。
> **证据口径**：数字来自对 llm-gateway 源码与设计文档的阅读（2026-11）；本项目落地时以自己的测试为准，不把这里的数字当承诺。

---

## 1. 一句话结论

llm-gateway 是一个「多租户 AI 网关」：知识库 RAG、Agent 编排、模型网关、Vue 3 管理后台四块。我们是「单产品的出书应用」，只取其中**单租户、单产品够用**的那一层，做成 `eb-ai-worker` 里的 AI 轻层。

| 它解决的问题 | 我们是否要 | 我们的做法 |
|---|---|---|
| 多租户、API Key 售卖、模型 Key 池 | ❌ 不要 | 单租户；`eb_ai_provider` 存端点与密文 Key |
| 通用 Agent 编排 + 多工具 + 工作流 DSL | ⚠️ 部分 | 只保留访谈这一条 LangGraph4j 图，不引入 DSL |
| 知识库 RAG | ✅ 要 | 家族记忆检索：Chroma + MySQL ngram + RRF |
| SSE 流式契约 | ✅ 要 | 沿用事件命名、心跳、断线续传约定 |
| 限流 / 计量 / 熔断 | ✅ 要（简化） | 三层限流、按书记账、三档熔断 |
| 管理后台 | ✅ 要（重做） | 同仓 `apps/admin`，信息架构参考，不复制代码 |

---

## 2. 技术底座与版本经验

这些是它验证过的版本组合，我们**同线起步**，但以本项目 `pom.xml` 为准：

| 依赖 | 它锁的版本 | 经验 |
|---|---|---|
| JDK / Spring Boot | 17 / 3.5.16 | 3.5 是 3.x 最后一条线；父 POM **必须写死** 3.5.x，不要被 Central 的 4.x release 带走 |
| Maven | ≥ 3.9 | 3.5/3.6 跑不动 Boot 3.5 的插件链（`maven-compiler-plugin` 直接报 requires Maven 3.6.3） |
| langchain4j | 1.23.0 | 1.x API 已冻结；`langchain4j-chroma` 必须同源（1.23.0 线对应 beta33） |
| langgraph4j | 1.9.9 | 该版本 pom 锁死 `langchain4j.version=1.23.0`；图执行 `recursionLimit=25` |
| MyBatis-Plus | 3.5.18.1 | 3.5.18 的 hotfix；`extension` 与 `spring-boot3-starter` 必须同版 |
| bucket4j | 8.10.1 | groupId 是 `com.bucket4j`；单机内存实现够用 |
| Testcontainers | 1.21.4 | 走 Boot BOM；**不要升 2.x**，2.x 全模块改名，旧坐标会报 version missing |
| AWS SDK S3 | 2.46.7 | `endpointOverride` + `forcePathStyle(true)` 对接任意 S3 兼容存储；不用 MinIO 客户端 |

> **对我们的启示**：版本锁定不是洁癖，是「换一台机器仍能构建」的前提。我们的 CI 与开发机统一 Maven 3.9.x、JDK 17。

---

## 3. 分层与代码红线

llm-gateway 的分层是 `domain / application / infrastructure / presentation / common`，真正的价值在**依赖方向**而不是目录名：

1. `domain` 的 `pom.xml` **禁止**出现 `spring-boot-starter-*`、`langchain4j-*`、`langgraph4j-*`、`mybatis-*`、S3/SDK 等依赖；
2. 领域模型**不带注解**（无 `@Entity` / `@Table` / `@JsonProperty`），持久化映射放 infrastructure 的 `*PO` + Converter；
3. Controller 不许直接调 Mapper；Application 层不写 SQL、不写 HTTP；
4. 工具注解只允许出现在 `infrastructure.tool`，领域层只认 `AgentTool` 接口；
5. 用 Maven Enforcer 把第 1 条做成**构建失败**，而不是 code review 口头约定；
6. 每个可替换实现配一份**契约测试**（同一套抽象测试跑两个实现），例如 Agent 运行端口要覆盖：单工具、双工具串联、超轮次熔断、工具异常降级。

> 我们的落地：根包与 Maven groupId 固定为 `io.r0ad.echobook`（见 `03` §3.2）；`eb-domain` 不允许 Spring；`eb-infrastructure` 才允许 MyBatis/S3/HTTP；ArchUnit 在 CI 里守这条线（见 `03` §5、`09`）。

---

## 4. 鉴权、密钥与模型适配

### 4.1 API Key 与模型 Key 分开

- 对外 API Key 形如 `sk-agw-…`，**只存 SHA-256 哈希**，前缀用于检索，明文只在创建时返回一次；
- 上游模型 Key 存 `agw_system_config.llm_api_key_cipher`：**AES-256-GCM**，随机 12 字节 IV、128 位认证标签，Base64 落库；
- 接口返回一律脱敏（`sk-1…cdef`）；更新语义是「空=不修改，`-`=清除」，清除走显式更新，不能靠 `null` 穿透；
- 多租户 Key 池的价值是「一把 Key 挂了不至于全站不可用」，代价是租户模型侵入业务。

> 我们的取舍：**不做多租户 Key 池**。`eb_ai_provider` 一行一个能力（chat/embeddings/transcriptions/speech），字段 `base_url / model / api_key_cipher / capabilities`。理由见 `03` §4.5：家庭自托管只需要一个端点，运维复杂度要压到最低。

### 4.2 模型适配与回退

- 统一成 OpenAI 兼容协议，供应商差异用适配器抹平；
- 候选模型按 `enabled → 冷却中 → 能力不满足（如要 tools 但模型不支持）` 过滤；
- 上游 `408 / 429 / 5xx` 时**重试下一个候选（≤1 次）**，尊重 `Retry-After`；连续失败进入冷却；
- 切换模型不改业务代码，只改配置。

> 我们的落地：`LlmClient` 单接口 + `OpenAiCompatibleClient`；失败重试一次、然后降级到 fallback 端点；不追求「智能路由」（收益低、复杂度高）。

---

## 5. 限流与排队：先想清楚拒绝的姿态

设计上是四层，按「越靠前越便宜」排列：

| 层 | 维度 | 算法 | 超限 |
|---|---|---|---|
| L1 并发 | 租户 | 信号量 | 429 `concurrency_exceeded` |
| L2 QPS | 租户 / key | 令牌桶（bucket4j 本地；多实例切 Redis Lua） | 429 `rate_limit_exceeded` |
| L3 日 token | 租户 | 固定窗口 `INCRBY` + 当日 TTL | 429 `daily_token_limit_exceeded` |
| L4 上游并发 | 模型 / 供应商 | 连接与在途请求上限 | 排队或 429 |

关键细节，比「四层」这个词更有用：

- **429 必须带 `Retry-After`**，否则客户端只能盲目退避；
- 单机优先本地令牌桶，多实例才切 Redis：每次请求多一次往返，P99 会多约 2ms，用 `ratelimit.mode=local|redis` 切；
- 对话线程池 `core 4 / max 16 / queue 64`，饱和策略用 **AbortPolicy**：满了直接 429 + `Retry-After: 5`，**绝不用 CallerRunsPolicy**——那会把对话顶回 Tomcat 请求线程，队列一满整站无响应；
- SSE 建流前就要拒绝，不要建流后再报错；前端收到 `429_001` 时倒计时 5s，不要自动重放。

> 我们的落地：按「用户 / 书 / AI 任务」三层，bucket4j + Valkey Lua；AI 任务池同样用 AbortPolicy，拒绝即 429。

---

## 6. SSE 契约：一条流、事件名承载语义、必须收尾

llm-gateway 的 SSE 约定可以直接抄结构（不抄代码）：

1. **一条流**：正文、工具、引用、链路都进同一条 SSE，按 `seq` 排序，前端按 `event:` 分派；不搞「正文一条、日志一条」。
2. **事件名承载语义**：`event: tool.call.start`，`data` 只放负载，不在 data 里再塞 `type`。
3. **可断线续传**：实现 `Last-Event-ID`，服务端保留最近 5 分钟事件（Redis List），重连只补 `seq > lastEventId`；回放是纯读，不能重放写操作或再次触发工具。
4. **失败也要收尾**：任何异常都必须发 `run.end`（带 `error` / `termination`），不能静默断开，否则前端永远转圈。
5. **心跳 15s**：`event: ping`，空 data。

事件集合（它的版本）：

```text
run.start → step.start → message.delta* → tool.call.start → tool.call.end
          → citation* → message.end → run.end
```

`run.end` 必带 `termination`（完成 / 超轮次 / 超时 / 超 token / 工具错误 / 客户端取消），并落库——否则事后无法统计「到底为什么停」。

> 我们的落地：事件集合按业务裁剪（`message.delta/done`、`memory.extracted/conflict`、`conversation.state`、`outline.progress/ready`、`heartbeat`），但**保留「一条流 + seq + Last-Event-ID + 必须收尾」四条硬约定**（见 `04` §6）。

---

## 7. RAG 管线：分块、混合检索、RRF

### 7.1 分块

- 父子块：父块给上下文，子块做检索命中；子块命中后回溯父块送给模型；
- 按 token 切，保留重叠区，块大小与重叠是**知识库级配置**，不是全局常量；
- 上传后异步解析，状态机（待解析 / 解析中 / 成功 / 失败），失败原因要能在后台看到。

### 7.2 混合检索

```text
vectorHits  = 向量检索（先按相似度阈值裁）
keywordHits = MySQL ngram FULLTEXT（MATCH ... AGAINST，取秩）
fused       = RRF(vectorHits, keywordHits, alpha = 0.5, k = 60)
```

四个容易踩错的点：

1. **阈值不能套在融合分上**：RRF 分是 `1/(k+rank)` 量级（约 0.008–0.016），拿 0.6/0.75 的相似度阈值去卡会把结果全裁掉；
2. **RRF 只用秩**：向量分与 BM25 族量纲不同，线性加权是错的；
3. `alpha` 的方向是**关键词权重**（0=纯向量，1=纯关键词），不是「向量权重」；
4. 融合后如需再排序，接 rerank；没有 rerank 就用融合序，额外调用默认关闭。

> 我们的落地：`bookId` 强制过滤；story 段落 200–500 字；向量 top20 + ngram top20 → RRF k=60 → top8；rerank 可选（见 `03` §4.2、`13` §4）。

---

## 8. Agent 编排与熔断

### 8.1 图结构

```text
START → agent ⇄ tools → summarize → END
```

- `agent` 决定「直接回答 / 调工具」；`tools` 执行后回到 `agent`；
- `summarize` 在收尾时用「不要再请求工具」再问一次，保证有可读回答；
- 熔断做在**条件边**上，不是 `while` 里 `break`：LangGraph4j 会 checkpoint 状态，`break` 之后状态里没有「为什么结束」，回放不出来。

### 8.2 三重熔断

| 阈值 | 触发后 |
|---|---|
| 最大轮次 `maxTurns` | `termination=MAX_TURNS`，走 summarize |
| 工具调用总次数 `maxToolCalls`（与轮次独立计数） | `termination=MAX_TOOL_CALLS` |
| 超时 + token 预算 | `termination=TIMEOUT / TOKEN_BUDGET` |

`agent_run` 状态码：`0 运行中 / 1 完成 / 2 失败 / 3 超轮次 / 4 超时 / 5 超 token / 6 等待用户输入`。工具结果落库前截断（约 2KB），避免日志表被大结果撑爆。

### 8.3 工具安全（记录，不采纳）

它做了 NL2SQL 三重防线（语法、只读、行数上限）与 HTTP 工具的 SSRF 防护（协议/域名/IP 段/重定向白名单）。**我们不需要通用工具**：访谈 Agent 只读「本书上下文包」，工具白名单最多三个（检索记忆、读原文、标记待确认），没有 SQL、没有任意 HTTP。

> 我们的落地：访谈图自己写在 `eb-ai-worker`；只借鉴「图 + 条件边 + 终止原因落库 + 检查点」结构（见 `05` §4）。

---

## 9. 用量计量与可观测

- 请求级记账：每次模型调用记 `tokens_in / tokens_out / latency / model / status`；
- 按租户、按天汇总；超限的请求**不消耗上游 token**（在调用前就拒绝）；
- 全链路 trace：`trace_id` 透传到模型/工具调用；`agent_run` 与 `step` 可回放；
- 管理后台把「解析失败原因、调用链、用量」做成可点开的三张表——运营不需要看日志文件。

> 我们的落地：`eb_usage_ledger` 按 `book_id / story_id` 记账；成本看板按书聚合；不做对外计费。

---

## 10. 工作流 DSL：为什么我们不要

llm-gateway 有一套 Dify 式工作流：画布、版本发布、服务令牌（`wf-agw-…` / `ag-agw-…` / `agw-svc-…`），令牌绑定租户与工作流，只能调 run 接口。它解决的是「一个网关要给很多业务方编排不同 Agent」。

我们的访谈流程只有一条主线（读上下文 → 提问 → 等回答 → 评估 → 再问或收尾），把它做成 DSL 是**用配置复杂度换不存在的复用**。所以：

- 不引入 DSL、画布、服务令牌、发布版本；
- 访谈流程用代码里的 LangGraph4j 图，改流程走代码评审与测试；
- 如果未来真的出现「多种访谈风格」需求，优先做**配置化的提示词/策略**，仍不做通用画布。

---

## 11. 文档制度（这部分最值得学）

llm-gateway 的设计文档用三类标记，强制区分「读到的」「决定的」「被要求的」：

| 标记 | 含义 | 要求 |
|---|---|---|
| `[证据]` | 在上游源码/文档里实际读到 | 写清项目、文件、行号或版本 |
| `[决策]` | 没有现成实现，基于约束做的取舍 | **必须跟「因为…」**，可被质疑、可推翻 |
| `[约束]` | 需求硬性要求 | 不可协商，违反即返工 |

其它习惯：

- 每篇模块文档固定七节：领域模型 → 端口/契约 → 时序 → 表结构与索引 → 安全边界 → 测试点 → 证据索引；
- 未定项写 `⚠ 待定` + 文末清单，不写「后续再说」；
- 先改设计文档、评审通过再改代码；代码先行视为设计缺陷；
- 文档与源码冲突时，**以源码为准并回来修文档**，不反过来改代码迁就文档。

> 我们的落地：`docs/03`–`docs/14` 已采用 `[证据]/[决策]/[约束]`；`AGENTS.md` 把「先规格后代码」固化成流程。

---

## 12. 采纳 / 不采纳一览

| 能力 | 采纳 | 说明 |
|---|---|---|
| 分层红线 + Enforcer + 契约测试 | ✅ | 原样学结构，代码自写 |
| AES-256-GCM 存密钥、脱敏返回 | ✅ | 单租户简化版 |
| 429 + `Retry-After`、AbortPolicy | ✅ | 拒绝姿态比限流算法更重要 |
| SSE 五条硬约定 | ✅ | 事件集合按业务裁剪 |
| 父子块 + 向量/ngram + RRF(k=60, α=0.5) | ✅ | 强制 `bookId` 过滤 |
| LangGraph4j 图 + 条件边熔断 + 终止原因落库 | ✅ | 只做访谈一条图 |
| 按书/篇的用量记账 | ✅ | 不做对外计费 |
| 管理后台信息架构（解析/链路/用量） | ✅ | 重做 UI，不复制代码 |
| 多租户、API Key 售卖、`sk-agw-` | ❌ | 与开源非商业定位冲突 |
| 模型 Key 池、租户级配额 | ❌ | 家庭场景一把 Key 足够 |
| 工作流 DSL、画布、服务令牌 | ❌ | 一条主线，不需要编排平台 |
| NL2SQL / 任意 HTTP 工具 | ❌ | 访谈不需要，安全面太大 |
| 视频/多模态网关 | ❌ | 本项目 P1 只做文字+照片 |

---

## 13. 许可证与引用边界

- llm-gateway 是**参考实现**：不加入 `pom.xml`、不作为可选依赖、不要求部署、启动不探测；
- **不复制源码**：避免双份维护与许可证混淆；只借鉴结构、参数与踩坑；
- 如果未来需要引用它的具体代码片段，必须单独核对两边的许可证并记录在 PR 里；
- 本文只写项目名，不写仓库路径；外部读者不需要访问任何本机路径；
- 本项目仍然可以「只配一个 OpenAI 兼容端点」独立运行——这条是硬约束，不因参考笔记而改变。

---

## 14. 与其它文档的关系

| 想知道 | 去哪 |
|---|---|
| 为什么不做通用网关、AI 轻层四件事 | `03` §4 |
| Provider 协议与 local/cloud/hybrid | `03` §4.5、`05` §2.6 |
| 会话、记忆分层、上下文包 | `13` |
| 书籍整理与编排 | `14` |
| 自托管部署与端点无关性 | `12` §14 |
| 开源边界与不做 open-core | `11` §4、§13 |
