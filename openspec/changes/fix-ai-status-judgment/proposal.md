# Proposal

## Why

会话页把 `/api/v1/meta` 的 `ai.mode` 当作「AI 已接入 / AI 未配置」的唯一依据，但服务端计算该字段时复制了一份与真实装配不同的规则：`MetaController` 在未显式配置 `base-url` 时按空串处理，而实际决定 LLM 装配的 `AiProperties` 默认使用 DeepSeek 端点；key 仅空白时两份规则也相反。结果是只配置 key 时后端实际调用真实 LLM，页面却显示「AI 未配置 · 本地回复」。

## What Changes

- `/api/v1/meta` 的 AI 模式与模型改为来自与生成器装配同源的运行时状态：可用即 `llm`，否则 `stub`。
- 不新增密钥暴露面，不改变环境变量名称、模型调用逻辑或前端文案。

## Capabilities

### New Capabilities

（无）

### Modified Capabilities

- `app-shell`: 会话页显示的 AI 状态必须与实际运行时一致；补充只配置 key（使用默认端点）、key 空白等判定场景。

## Impact

- 后端 `MetaController`、新增应用层状态端口及基础设施适配器；`AiProperties` 与 `ApplicationConfig` 的装配行为不变。
- 无数据库、API 契约字段、前端或依赖变更。
