# Tasks

## 1. 领域与应用层

- [x] 1.1 记忆领域模型与端口
  - Files: `server/eb-domain/src/main/java/io/r0ad/echobook/domain/memory/{MemoryType,MemoryStatus,Memory,MemoryRepository,MemoryExtractor,CandidateMemory,ExtractionInput}.java`
  - Tests: `server/eb-domain/src/test/java/io/r0ad/echobook/domain/memory/{MemoryTest,MemoryExtractionTest}.java`
  - Verify: `cd server && ./mvnw -B -q -pl eb-domain test`
- [x] 1.2 规则抽取器
  - Files: `server/eb-application/src/main/java/io/r0ad/echobook/application/memory/RuleBasedMemoryExtractor.java`
  - Tests: `server/eb-application/src/test/java/io/r0ad/echobook/application/memory/RuleBasedMemoryExtractorTest.java`（亲属/地点/无候选/去重/上限）
  - Verify: `cd server && ./mvnw -B -pl eb-application -am test -Dtest=RuleBasedMemoryExtractorTest`
- [x] 1.3 MemoryService
  - Files: `server/eb-application/src/main/java/io/r0ad/echobook/application/memory/MemoryService.java`
  - Tests: `server/eb-application/src/test/java/io/r0ad/echobook/application/memory/MemoryServiceTest.java`（出处过滤、去重保状态、确认幂等、忽略后默认列表）
  - Verify: `cd server && ./mvnw -B -pl eb-application -am test -Dtest=MemoryServiceTest`

## 2. 持久化与装配

- [x] 2.1 V3 迁移与 JDBC 仓储
  - Files: `server/eb-infrastructure/src/main/resources/db/migration/V3__memory.sql`、`server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/persistence/JdbcMemoryRepository.java`
  - Tests: `server/eb-infrastructure/src/test/java/io/r0ad/echobook/infrastructure/persistence/JdbcMemoryRepositoryTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcMemoryRepositoryTest`
- [x] 2.2 Bean 装配与 dev-lite 数据
  - Files: `server/eb-infrastructure/src/main/java/io/r0ad/echobook/infrastructure/config/ApplicationConfig.java`、`server/eb-bootstrap/src/main/resources/application.yml`（如需）
  - Verify: `cd server && ./mvnw -B -q -DskipTests package`

## 3. HTTP 与端到端

- [x] 3.1 MemoryController 与视图
  - Files: `server/eb-presentation/src/main/java/io/r0ad/echobook/presentation/api/{MemoryController,MemoryView}.java`（或并入 `Views`）
  - Tests: `server/eb-presentation/src/test/java/io/r0ad/echobook/presentation/api/MemoryControllerTest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=MemoryControllerTest`
- [x] 3.2 HTTP 级 E2E
  - Files: `server/eb-bootstrap/src/test/java/io/r0ad/echobook/bootstrap/MemoryE2ETest.java`
  - Verify: `cd server && ./mvnw -B -pl eb-bootstrap -am test -Dtest=MemoryE2ETest`

## 4. 文档、验证与合并

- [x] 4.1 文档同步
  - Files: `docs/04-数据模型与接口契约.md`（V3/API）、`docs/13-记忆与对话系统.md`（P1 已落地范围）、`README.md`（能力一句）
  - Verify: `python scripts/check_links.py`
- [x] 4.2 全量验证
  - Verify: `cd server && ./mvnw -B verify`；`python scripts/check_links.py`；`docker compose --env-file .env.example -f deploy/docker-compose.yml config`；`openspec validate add-memory --strict`
- [x] 4.3 合并回 main
  - Verify: `git switch main && git merge --no-ff change/add-memory -m "merge: add-memory" && git worktree remove .worktrees/add-memory && git switch main`
  - 合并后勾选本文件全部条目并提交 `docs(spec): 勾选 add-memory 完成`
