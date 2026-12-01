## 1. 生成器预算与重试

- [x] 1.1 `LlmReplyGenerator` 首次预算 1000、空回复重试 2000；补 `emptyCompletion` 判定与单测（RED→GREEN）
- [x] 1.2 `LlmMemoryExtractor` 预算 1000；`LlmDraftGenerator` 保持 1200

## 2. 失败可诊断

- [x] 2.1 三个生成器回退时写 WARN（链路、模型、异常类型/消息，不含提示词与原文）
- [x] 2.2 单测断言回退路径仍返回确定性结果

## 3. 验证与合并

- [x] 3.1 `cd server && ./mvnw -B verify` 全绿
- [x] 3.2 真实 LLM 冒烟 `RealLlmAiE2ETest` 1/1
- [x] 3.3 链接/配置门禁后 `--no-ff` 合并 main
