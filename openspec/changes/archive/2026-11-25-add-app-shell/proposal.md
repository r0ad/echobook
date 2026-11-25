# add-app-shell

## Why

服务端已经跑通建书、文字/照片讲述、会话与 SSE、记忆、引用优先成稿、12 主题目录和 PDF 预览，但四端界面一个都没有。用户能看到的产品目前只存在于 curl 和测试里；没有可点击的入口，主路径无法被真实用户验证，也无法暴露交互层的问题（空状态、错误提示、上传反馈、SSE 断流、PDF 打开方式）。

本 change 先交付「桌面 + Web」共享的 Vue 3 界面，并接真实后端，让主路径第一次可以从界面点通；Tauri 2 桌面壳同步落地，Android/iOS 打包留到下一 change。

## What Changes

- 新建 `app/`（Vue 3 + Vite + TypeScript + Pinia + Vue Router + Element Plus），提供：
  - 书架：列出我的书、创建书；
  - 讲述页：写文字讲述、上传照片、查看已写篇目；
  - 会话页：开会话、发消息、显示追问回复（SSE 流式）、暂停；
  - 记忆页：抽取候选、确认/忽略、按状态筛选；
  - 成稿页：生成成稿、逐段展示原文出处、切换版本；
  - 目录页：生成 12 主题目录、查看章节与缺口；
  - 预览页：请求 PDF 预览、显示页数、下载/新窗口打开。
- 桌面壳：`app/src-tauri`（Tauri 2）加载同一前端产物，提供 Windows/macOS 构建配置与开发命令。
- 一条 Playwright E2E：真实启动后端（dev-lite）与前端，从建书走到 PDF 预览，并断言页面数据与接口返回一致。
- 文档：README 增加「从界面跑通」步骤；ROADMAP 标记客户端第一阶段。

## Impact

- 新增：`app/`（前端工程、Tauri 配置、E2E）、`docs/superpowers/plans/2026-11-25-add-app-shell.md`（执行视图）。
- 修改：`README.md`、`ROADMAP.md`、`.gitignore`（Node/Tauri 产物）。
- 不改服务端行为；若发现接口缺口，单独记录并以最小方式补。
- 无新增服务端依赖；前端依赖均为 MIT/Apache-2.0（Vue、Vite、Pinia、Vue Router、Element Plus、Playwright）。
