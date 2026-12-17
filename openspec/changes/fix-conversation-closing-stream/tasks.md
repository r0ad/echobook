# Tasks

- [x] 1.1 在控制器测试中复现收尾消息被流式端点漏掉，运行 `server\\mvnw.cmd -pl eb-presentation -am -Dtest=ConversationControllerTest -Dsurefire.failIfNoSpecifiedTests=false test` 确认红灯。
- [x] 1.2 修复流式端点选择最新非用户回复并报告真实角色，重跑上述测试与后端全量 `server\\mvnw.cmd -B verify`。
- [x] 2.1 在前端回复展示单元测试中覆盖助手流式与系统收尾即时展示，运行 `node_modules\\.bin\\vitest.cmd run src/lib/conversationReply.test.ts` 确认红灯。
- [x] 2.2 接入回复展示决策并让流式目标保持响应式，运行前端全部测试、`vue-tsc --noEmit`、生产构建。
- [x] 3.1 重建并重启本地应用，实际验证收尾即时可见且刷新一致，记录证据并清理临时数据。
