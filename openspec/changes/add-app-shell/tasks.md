# Tasks — add-app-shell

## 1. 工程骨架

- [x] 1.1 创建 `app/`（package.json、Vite、TS、Pinia、Router、Element Plus、`index.html`、`vite.config.ts`），`pnpm install` 成功、`pnpm build` 通过
- [x] 1.2 实现 API 客户端（信封解包、`X-Demo-User`、`ApiError`、requestId）、布局与路由（书架/讲述/会话/记忆/成稿/目录/预览），`pnpm build` 通过

## 2. 主路径页面

- [x] 2.1 书架页：列表、空状态、建书表单、错误重试；`pnpm build` 通过
- [x] 2.2 讲述页：文字提交、照片上传、篇目列表、字数校验；`pnpm build` 通过
- [x] 2.3 会话页：创建会话、发消息、SSE 流式显示、暂停、刷新恢复；`pnpm build` 通过
- [x] 2.4 记忆页：抽取、待确认/已确认筛选、确认/忽略；`pnpm build` 通过
- [x] 2.5 成稿页：生成、逐段出处、版本切换；`pnpm build` 通过
- [x] 2.6 目录页与预览页：生成目录、缺口展示、PDF 页数与下载；`pnpm build` 通过

## 3. 桌面壳与 E2E

- [x] 3.1 Tauri 2 薄壳（`src-tauri`、配置、开发/构建脚本），`cargo check` 或 `tauri build --debug` 通过（或记录环境阻塞）
- [x] 3.2 Playwright E2E：真实启动后端与前端，建书→讲述+照片→会话→记忆→成稿→目录→PDF 预览，断言 DOM 与接口一致；`pnpm e2e` 通过

## 4. 收尾

- [x] 4.1 文档：README 增加界面跑通步骤、ROADMAP 标记客户端第一阶段、AGENTS 计数更新
- [x] 4.2 全量验证：`pnpm build`、`pnpm e2e`、`./mvnw -B verify`、`check_links.py`、compose config、`openspec validate --strict`
- [ ] 4.3 `--no-ff` 合并 main、删 worktree、勾选本文件并提交
