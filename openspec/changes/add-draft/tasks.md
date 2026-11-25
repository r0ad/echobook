# Tasks — add-draft

## 1. 领域与应用

- [x] 1.1 成稿领域模型与端口
  - Files: `server/eb-domain/src/main/java/io/r0ad/echobook/domain/draft/{Draft,DraftParagraph,DraftRepository,DraftGenerator,GenerateDraftInput,GeneratedDraft,GeneratedParagraph,DraftWithParagraphs}.java`
  - Tests: `server/eb-domain/src/test/java/io/r0ad/echobook/domain/draft/DraftTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-domain test -Dtest=DraftTest`
- [x] 1.2 确定性成稿生成器
  - Files: `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/StubDraftGenerator.java`
  - Tests: `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/StubDraftGeneratorTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-application -am test -Dtest=StubDraftGeneratorTest`
- [x] 1.3 DraftService（成员校验、版本、出处校验、待确认标记）
  - Files: `server/eb-application/src/main/java/io/r0ad/echobook/application/draft/DraftService.java`
  - Tests: `server/eb-application/src/test/java/io/r0ad/echobook/application/draft/{DraftServiceTest,InMemoryDraftRepository}.java`
  - Verify: `cd server && ./mvnw -B -pl eb-application -am test -Dtest=DraftServiceTest`

## 2. 持久化与装配

- [x] 2.1 Flyway V4 + JDBC 仓储
  - Files: `server/eb-infrastructure/src/main/resources/db/migration/V4__draft.sql`、`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcDraftRepository.java`
  - Tests: `server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/persistence/JdbcDraftRepositoryTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcDraftRepositoryTest`
- [x] 2.2 Bean 装配
  - Files: `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/config/ApplicationConfig.java`
  - Verify: `cd server && ./mvnw -B -DskipTests compile`

## 3. HTTP

- [x] 3.1 DraftController 与视图
  - Files: `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/{DraftController,Views}.java`
  - Tests: `server/eb-presentation/src/test/java/io/r0ad/echobook/presentation/api/DraftControllerTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=DraftControllerTest`
- [x] 3.2 HTTP 级 E2E
  - Files: `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/DraftE2ETest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-bootstrap -am test -Dtest=DraftE2ETest`

## 4. 文档、验证与合并

- [x] 4.1 文档同步
  - Files: `docs/04-数据模型与接口契约.md`（V4/API）、`docs/05-AI能力设计.md`（成稿实现状态）、`README.md`（能力一句）
  - Verify: `python scripts/check_links.py`
- [x] 4.2 全量验证
  - Verify: `cd server && ./mvnw -B verify`；`python scripts/check_links.py`；`docker compose --env-file .env.example -f deploy/docker-compose.yml config`；`openspec validate add-draft --strict`
- [x] 4.3 合并回 main
  - Verify: `git switch main && git merge --no-ff change/add-draft -m "merge: add-draft" && git worktree remove <worktree> && git switch main`
  - 合并后勾选本文件全部条目并提交 `docs(spec): 勾选 add-draft 完成`
