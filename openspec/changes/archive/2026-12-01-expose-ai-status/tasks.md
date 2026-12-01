# Tasks

## 1. 服务端

- [x] 1.1 `ApiIntegrationTest` 增加 meta `ai.mode=stub` / `ai.model` / 不含 key 断言（RED）；`cd server && ./mvnw -B -pl eb-bootstrap -am -Dtest=ApiIntegrationTest test`
- [x] 1.2 `MetaController` 返回 `ai` 字段；同一命令 GREEN；`./mvnw -B verify`

## 2. 前端

- [x] 2.1 `api/types.ts` 加 `MetaInfo`、`api/client.ts` 加 `meta()`；`pnpm test` 覆盖解析
- [x] 2.2 `ConversationView.vue` 顶部 `.ai-status` 显示模式与模型，失败静默；`pnpm build`
- [x] 2.3 `e2e/desktop/ai-status.spec.ts`：真实后端建书进会话，断言「本地回复」；`pnpm e2e --project=desktop`

## 3. 收尾

- [x] 3.1 更新 `app/README.md` 与根 `README.md` 的 AI 说明
- [x] 3.2 `pnpm test`、`pnpm build`、`pnpm e2e`、`./mvnw -B verify`、`check_links.py`、`compose config`、`openspec validate expose-ai-status --strict`
- [x] 3.3 `git merge --no-ff change/expose-ai-status`、删 worktree、勾选并提交
