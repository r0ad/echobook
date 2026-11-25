# Tasks

> 规则：每个任务先写失败测试，再写最小实现；每完成一个任务打一次 Conventional Commit。验证命令在仓库根目录执行。

## 1. 平台骨架

- [x] 1.1 建 Maven 多模块与 Wrapper
  - Files: `server/pom.xml`、`server/eb-{common,domain,application,infrastructure,presentation,bootstrap}/pom.xml`、`server/mvnw*`、`.mvn/wrapper/maven-wrapper.properties`
  - 验证：`cd server && ./mvnw -B -DskipTests package` 退出码 0
- [x] 1.2 `eb-common`：`ApiResponse`、`ErrorCode`、`BusinessException`
  - 先写测试：成功工厂写 `code=0`；错误码带默认 HTTP 状态
  - 验证：`cd server && ./mvnw -B -pl eb-common test`
- [x] 1.3 请求 ID 与统一异常
  - 先写测试：带/不带 `X-Request-Id` 的 MockMvc；未知异常不泄露堆栈
  - 验证：`cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=RequestIdFilterTest,GlobalExceptionHandlerTest`
- [x] 1.4 `GET /api/v1/meta` 与 `/actuator/health`
  - 先写测试：dev-lite profile 下 `code=0`、`data.profile` 含 `dev-lite`
  - 验证：同上模块 `-Dtest=MetaControllerTest`
- [x] 1.5 ArchUnit 守护 domain
  - 先写测试：domain 包不得依赖 Spring/MyBatis/AWS/Servlet
  - 验证：`cd server && ./mvnw -B -pl eb-domain test -Dtest=DomainPurityTest`

## 2. P1 第一条闭环

- [x] 2.1 Flyway `V1__init.sql` + 实体 + JDBC 仓储
  - 先写测试：H2 上插入/查询书、成员、讲述、照片；唯一约束与索引存在
  - 验证：`cd server && ./mvnw -B -pl eb-infrastructure -am test -Dtest=JdbcBookRepositoryTest`
- [x] 2.2 应用服务：建书、写讲述、成员校验
  - 先写测试：标题空白 400；讲述 <20 字 400；非成员查书 404；owner 自动成为成员
  - 验证：`cd server && ./mvnw -B -pl eb-application test`
- [x] 2.3 REST 接口与 DTO
  - 先写测试：`POST/GET /api/v1/books`、`POST/GET .../stories` 的 201/200/400/404
  - 验证：`cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=BookControllerTest,StoryControllerTest`
- [x] 2.4 照片上传与读取
  - 先写测试：JPEG 201；11 MB 413；txt 415；非成员 404
  - 验证：`cd server && ./mvnw -B -pl eb-presentation -am test -Dtest=AssetControllerTest`
- [x] 2.5 dev-lite 种子与启动冒烟
  - 先写测试：空库启动后有 demo 用户与示例书；二次启动不重复
  - 验证：`cd server && ./mvnw -B -pl eb-bootstrap -am test -Dtest=DevLiteSeedTest`

## 3. 交付物与流程

- [x] 3.1 `deploy/Dockerfile.server` + compose `app.build`；`docker compose config` 通过
- [x] 3.2 `AGENTS.md` 增「版本控制与合并」节：main 保护、change 分支、每任务一提交、完成后 `--no-ff` 合并、更新 main 并签出
- [x] 3.3 `README.md` 快速开始改为 `cd server && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite`
- [x] 3.4 全量验证：`cd server && ./mvnw -B verify`、`python scripts/check_links.py`、`docker compose --env-file .env.example -f deploy/docker-compose.yml config`
- [x] 3.5 合并：`git merge --no-ff change/bootstrap-p0-skeleton` 到 main，签出 main，记录合并提交（6c5549d）
