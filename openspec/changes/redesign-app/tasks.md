# Tasks

## 1. 设计系统与外壳

- [x] 1.1 新增 `app/src/styles/tokens.css`，并写 `app/src/styles/tokens.test.ts` 断言必需令牌存在；`pnpm vitest run src/styles/tokens.test.ts`
- [x] 1.2 新增 `app/src/components/AppShell.vue`、`PageHeader.vue`、`EmptyState.vue`、`SectionCard.vue`，`App.vue` 改用 AppShell；`pnpm test && pnpm build`
- [x] 1.3 重做 `LoginView.vue`（品牌区 + 表单卡片 + 演示账号），保留 `.auth-submit`；`pnpm e2e --project=desktop -g "auth"`

## 2. 核心页面

- [x] 2.1 重做 `BooksView.vue`（书架网格、空态、新建卡片）；`pnpm build`
- [x] 2.2 重做 `BookView.vue`（讲述表单、照片、篇目卡片、下一步操作）；`pnpm e2e --project=desktop`
- [x] 2.3 重做 `ConversationView.vue`（消息气泡、输入区、降级提示）；`pnpm e2e --project=desktop`
- [x] 2.4 重做 `MemoryView.vue`（状态分段、记忆卡片、出处引用）；`pnpm build`

## 3. 成稿与成书页面

- [x] 3.1 重做 `DraftView.vue`（版本切换、段落与出处）；`pnpm build`
- [x] 3.2 重做 `OutlineView.vue`（章节卡、缺口、生成操作）；`pnpm build`
- [x] 3.3 重做 `PreviewView.vue`（PDF 视口、页数、下载/重生成）；`pnpm build`

## 4. 视觉回归与收尾

- [x] 4.1 新增 `app/e2e/desktop/visual.spec.ts` 与 `app/e2e/mobile/visual.spec.ts`，生成桌面 8 页 + 移动 4 页基线；`pnpm e2e --update-snapshots` 后 `pnpm e2e`
- [x] 4.2 更新 `app/README.md`、根 `README.md`、`ROADMAP.md`；跑 `mvnw -B verify`、`pnpm test`、`pnpm build`、`pnpm e2e`、`check_links.py`、`compose config`、`openspec validate redesign-app --strict`
- [x] 4.3 `git merge --no-ff change/redesign-app`、删 worktree、勾选任务并提交、签出 main
