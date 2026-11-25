# design：add-full-chain-e2e

## 目标

一条测试方法内跑完 P1 主路径，作为切片之间的「总闸」。不改生产行为（除非测试暴露真实断裂）。

## 测试位置与运行方式

- 文件：`server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/FullChainE2ETest.java`
- `@SpringBootTest(webEnvironment = RANDOM_PORT)` + `@ActiveProfiles("test")`（H2 + `target/test-uploads` + 种子用户）。
- 与现有 E2E 一致：`java.net.http.HttpClient` + `X-Demo-User: DevLiteSeed.DEMO_EMAIL`；JSON 用注入的 `ObjectMapper`；PDF 用 PDFBox `Loader` + `PDFTextStripper`（test scope 已有）。
- LLM 在 test profile 下没有 `ECHOBOOK_LLM_API_KEY`，`OpenAiReplyGenerator` 走 `StubReplyGenerator`，因此断言只依赖「回复引用了原话」而非具体措辞，保证可重复。

## 链路的接口选择

| 步骤 | 调用 | 断言 |
|---|---|---|
| 建书 | `POST /api/v1/books` | 201 + `data.id` |
| 写讲述 | `POST /api/v1/books/{id}/stories` | 201 + `data.id` |
| 传照片 | `POST /api/v1/books/{id}/assets`（multipart `file`） | 201 + `data.url` |
| 读照片 | `GET /api/v1/assets/{assetId}` | 200 + 字节与上传一致 + `image/png` |
| 开会话 | `POST /api/v1/books/{id}/conversations` | 201 + `data.id` |
| 追问 | `POST /api/v1/conversations/{id}/messages` | 201 + `data.reply.content` 非空且含原话细节 |
| 抽记忆 | `POST /api/v1/stories/{storyId}:extract-memories` | 200 + 至少 1 条 `status=pending` |
| 确认 | `POST /api/v1/memories/{memoryId}:confirm` | 200 + `status=confirmed` |
| 成稿 | `POST /api/v1/stories/{storyId}:generate-draft` | 200 + 每段 `sourceQuote` 是原文子串 |
| 目录 | `POST /api/v1/books/{id}/outline:generate` | 200 + `chapters` 非空 + `gaps` 数量 = 12 - 已覆盖 |
| 预览 | `POST /api/v1/books/{id}:render-preview` | 200 + `%PDF-` + 页数 ≥ 封面+目录+章数 + 文本含书名/章标题/原文 |
| 再预览 | 同上 | 页数与文本一致 |

## multipart 上传

`java.net.http` 没有 multipart publisher，测试内手工拼：

```text
--BOUNDARY\r\n
Content-Disposition: form-data; name="file"; filename="a.png"\r\n
Content-Type: image/png\r\n\r\n
<PNG bytes>\r\n
--BOUNDARY--\r\n
```

PNG 用 2×3 的最小合法字节（与 `ApiIntegrationTest` 相同），`POST` 后从 `data.url` 取 assetId 再 `GET` 回读。

## 真实 LLM 冒烟

新增 `@Test @Tag("real-llm") @EnabledIfEnvironmentVariable(named = "DEEPSEEK_API_KEY", matches = ".+")`：只走「建书 → 讲述 → 会话」，断言回复非 `[降级]`。缺 key 时 skipped；常规 `verify` 通过 `surefire.excludedGroups` 排除该 tag。

## CI 字体

`ci.yml` 的 `build` job 在 Ubuntu 上 `sudo apt-get install -y fonts-noto-cjk`（缓存跳过亦可），之后 `./mvnw -B verify`。若未来启用 `server` 构建条件仍成立。

## 风险

- 单测约 2–3 秒（H2 + 内存 stub + PDFBox），可接受。
- 若 CI 无字体，预览返回 503；本 change 安装字体并在 spec 中写明。
- 不改生产代码；若测试发现链路真实问题，修生产代码并在 Ruling 记录。

## 备选（不选）

- 用 Playwright/前端 E2E：P1 前端未开始。
- 拆成多个测试方法：无法证明「一条请求序列」能跑通，失去总闸意义。
- MockMvc 代替真实端口：无法验证 JSON/HTTP 契约与 multipart。
