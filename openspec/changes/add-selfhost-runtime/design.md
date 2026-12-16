# Design

## Context

后端已有 MariaDB Connector/J 与 Flyway MySQL 依赖，但只有默认 `application.yml`（dev-lite、H2、种子开启）。Compose 中 `ECHOBOOK_DB_URL` 等名称不是 Spring 属性，`prod` profile 不存在；`ECHOBOOK_ROLE`、Valkey、SeaweedFS 和 worker 命令也没有对应运行时实现。照片存储只有本地文件实现，默认 `./data/uploads` 位于容器可写层。

## Goals / Non-Goals

**Goals:** 用一个新的 profile 承接生产配置；默认 Compose 最小但完整；环境变量缺失快速失败；照片持久化；真实容器验收。

**Non-Goals:** 不引入新依赖或新存储后端；不实现缓存、对象存储、worker、TLS 自动化和多副本；不改任何业务 API。

## Decisions

1. 新增 `server/eb-bootstrap/src/main/resources/application-prod.yml`，继承公共配置并覆盖：
   - `spring.datasource.url: ${ECHOBOOK_DB_URL}`、`driver-class-name: org.mariadb.jdbc.Driver`、`username: ${ECHOBOOK_DB_USER:echobook}`、`password: ${ECHOBOOK_DB_PASSWORD}`；
   - `echobook.auth.jwt-secret: ${ECHOBOOK_JWT_SECRET}`（无开发默认值）；
   - `echobook.seed.enabled: false`、`echobook.storage.local-root: ${ECHOBOOK_STORAGE_ROOT:./data/uploads}`、允许来源通过 `ECHOBOOK_CORS_ALLOWED_ORIGINS` 覆盖。
   不把密钥写入镜像或 Compose。
2. 不在 prod profile 代码里硬编码 Docker DNS；Compose 用 `ECHOBOOK_DB_URL=jdbc:mariadb://mysql:3306/echobook?...` 传入，非容器部署者可指向外部 MySQL/MariaDB。
3. Compose 默认依赖只保留健康 MySQL。Valkey/SeaweedFS 等尚未接入的后端服务与 worker 放入 `experimental`/`local-ai`/`print` 非默认 profile；`app` 不再依赖它们。持久卷 `uploads` 挂到 `/app/data/uploads`。镜像运行时已安装 curl，健康检查改用 `curl -fsS`；Nginx 等 `app` 健康后启动。
4. 文档明确“默认可用”和“实验/规划中”的边界；根目录 `.env.example` 提供 MariaDB JDBC 格式及必需密钥，不提交真实 `.env`。
5. 用后端上下文测试验证 prod 禁用种子、缺少密钥时无法加载；真实 MySQL 行为用 Compose 验收而非 H2 替代。

## Risks / Trade-offs

- [MySQL 驱动兼容性] → 使用仓库已声明的 MariaDB Connector/J 与 `jdbc:mariadb:`，在真实 MySQL 8.4 容器跑全部迁移和最小 CRUD。
- [已有卷来自旧版 MySQL 配置] → 验收用独立 Compose 项目和卷名，不触碰用户现有容器/卷；文档提示备份后重建。
- [容器重建后照片丢失] → 以命名卷承载并实际删建 app 容器验证哈希。
- [缺失密钥的启动错误不够直白] → Spring 占位符未解析会 fail-fast，日志保留具体属性名；验收记录真实退出。
