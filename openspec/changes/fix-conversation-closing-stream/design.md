# Design: 会话收尾消息即时显示

## Root Cause

1. `ConversationService.postMessage` 达到追问上限时返回并保存的是 `SYSTEM` 消息；`ConversationRepository.findLastAssistantMessage` 只查 `ASSISTANT`。
2. `ConversationController.stream` 通过 `lastAssistant` 选择重放目标，因此收尾后重连会拿到上一条追问，而不是刚才的收尾。
3. `ConversationView.send` 把 POST 已经返回的所有回复都清空成流式占位；前端流式目标还是对响应式数组原始对象的引用，增量赋值并不触发视图更新。

## Decision

- 后端流式端点复用已经鉴权读取的 `ConversationDetail.messages`，按时间顺序选择最后一条非 `USER` 消息；不存在时再调用既有 `openingMessage`。不新增表、接口或仓储方法，`lastAssistant` 继续保留给开场判断等语义。
- `message.done` 的 `role` 取真实消息角色的小写值；助手追问仍为 `assistant`，收尾为 `system`。前端现有处理只依赖 `messageId`，不破坏既有流式事件名。
- 前端新增无副作用的回复展示决策函数：只有 `assistant` 回复使用空内容占位并请求流式重放；`system` 回复直接展示 POST 返回值。流式重放目标使用 Vue 响应式对象，使增量可见。

## Alternatives

- 仅修前端：能避免此次收尾问题，但其他流式客户端在收尾后重连仍会读到上一条追问。
- 仅改仓储查询包含 `SYSTEM`：会改变 `findLastAssistantMessage` 的既有语义，并影响开场判断和多个测试替身，故不采用。

## Verification

- 后端控制器测试先覆盖“详情含助手追问与系统收尾时，流重放收尾并上报 system”，在旧实现上确认失败；实现后跑对应模块与全量后端测试。
- 前端单元测试先覆盖展示决策，在旧逻辑没有该行为时确认失败；接入界面后跑前端测试、类型检查与构建。
- 重建并重启本地应用后，在浏览器验证收尾消息即时出现、刷新前后一致，并清理临时书籍。
