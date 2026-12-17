# 任务

## 1. 完整保留原始讲述的成稿

- [x] 1.1 先写失败测试覆盖模型只给部分原文、乱序/重复、完整 quote 但改写 `text`、超过 5 段时回退，以及回退保留问候/单字短句且标题跳过纯问候；验证命令：`cd server && ./mvnw -B -pl eb-infrastructure,eb-application -am -Dtest=LlmDraftGeneratorTest,StubDraftGeneratorTest -Dsurefire.failIfNoSpecifiedTests=false test`。
- [x] 1.2 实现模型段落按顺序逐字全覆盖校验、正文直接取自原文 quote、坏结果整份回退，以及确定性成稿短句与标题修正；验证命令同上，并通过 `cd server && ./mvnw -B verify`。

## 2. 预览收录并提示未编入目录的讲述

- [ ] 2.1 先写失败测试：`PreviewServiceTest` 中已确认成稿但不在最新目录的讲述应出现在末尾虚拟章且不改版本；全部已收录时无虚拟章且计数为 0；`PreviewControllerTest` 验证响应头；前端预览页在数量大于 0 时显示提示与目录链接。验证命令：`cd server && ./mvnw -B -pl eb-application,eb-presentation -am -Dtest=PreviewServiceTest,PreviewControllerTest -Dsurefire.failIfNoSpecifiedTests=false test` 以及 `cd app && pnpm test --run`。
- [ ] 2.2 扩展 `PreviewResult` 与 `PreviewController`、`PreviewService` 虚拟章与响应头，前端类型、客户端与预览页警示；执行 `cd server && ./mvnw -B verify`、`cd app && pnpm -r test && pnpm -r build`，并用隔离实时后端与浏览器检查新导入/确认讲述出现在预览、提示可见、目录版本不变。
