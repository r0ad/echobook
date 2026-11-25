# tasks：add-outline

## 1. 领域与归类

- [x] 1.1 领域模型：`OutlineTheme`（12 值 + 顺序）、`OutlineNodeType`、`OutlineNode`、`Outline`（chapters/gaps 派生）、`OutlineRepository`/`OutlineGenerator` 端口
  - 验证：`cd server && ./mvnw -B -pl eb-domain -am test`
- [x] 1.2 关键词归类器：`KeywordOutlineThemeClassifier`，12 主题关键词表，命中优先规则，未命中→UNSORTED
  - 验证：`./mvnw -B -pl eb-application -am test -Dtest=KeywordOutlineThemeClassifierTest`
- [x] 1.3 目录服务：`OutlineService.generate/get`，成员校验、版本递增、空书行为
  - 验证：`./mvnw -B -pl eb-application -am test -Dtest=OutlineServiceTest`

## 2. 持久化与装配

- [x] 2.1 V5 迁移 + `JdbcOutlineRepository`：保存版本与节点、按版本读取、最新版本、nextVersion
  - 验证：`./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcOutlineRepositoryTest`
- [x] 2.2 Bean 装配：`ApplicationConfig` 增加 generator/service
  - 验证：`./mvnw -B -pl eb-infrastructure -am test -DskipTests=false`

## 3. HTTP 与 E2E

- [x] 3.1 `Views.OutlineView` + `OutlineController`（generate/get）
  - 验证：`./mvnw -B -pl eb-presentation -am test -Dtest=OutlineControllerTest`
- [x] 3.2 HTTP E2E：建书 → 多主题讲述 → 生成 v1 → 缺口 → 再生成 v2 → 旧版可读 → 非成员 404
  - 验证：`./mvnw -B -pl eb-bootstrap -am test -Dtest=OutlineE2ETest`

## 4. 文档与收尾

- [x] 4.1 文档同步：docs/04（实现口径）、docs/14（实现进度）、README（能力与测试数）、ROADMAP
- [x] 4.2 全量验证：`./mvnw -B verify`、`python scripts/check_links.py`、compose config、`openspec validate add-outline --strict`
- [x] 4.3 合并：`git switch main && git merge --no-ff change/add-outline`，删 worktree，勾选本文件并提交
