# Proposal

## Why

设计文档已齐（PRD/架构/数据/AI/记忆/整理），但仓库里还没有一行服务端代码。要把「30 分钟跑通写一段→出稿→预览成书」从文档变成可验证的现实，必须先有一个可构建、可启动、可测试的工程骨架，再打通第一条「书 → 文字讲述 → 照片」的最小闭环。

## What Changes

- 建立 Java 17 + Spring Boot 3.5.x 的 Maven 多模块后端骨架（groupId `io.r0ad.echobook`），包含 `eb-common`、`eb-domain`、`eb-application`、`eb-infrastructure`、`eb-presentation`、`eb-bootstrap` 六个模块，`media/ai/print` worker 与 `admin-api` 先留占位（目录与依赖关系就位，不实现业务）。
- 统一 API 契约：响应信封 `{code,message,data,requestId}`、错误码枚举、`X-Request-Id` 请求过滤器、全局异常处理。
- 平台端点：`GET /actuator/health`、`GET /api/v1/meta`（应用名、版本、profile、能力标记）。
- 用 ArchUnit 测试守护 `eb-domain` 不依赖 Spring/MyBatis/AWS SDK 等框架。
- 打通 P1 第一条闭环：
  - `POST /api/v1/books` 建书；
  - `POST /api/v1/books/{bookId}/stories` 写一段文字讲述（状态草稿/完成，字数校验）；
  - `POST /api/v1/books/{bookId}/assets` 上传照片（本地磁盘存储，校验类型与大小）；
  - `GET /api/v1/books`、`GET /api/v1/books/{bookId}`、`GET /api/v1/books/{bookId}/stories` 查询。
- Flyway `V1__init.sql`：`eb_user`（演示用户）、`eb_book`、`eb_book_member`、`eb_story`、`eb_asset` 五张表与索引。
- 鉴权占位：`CurrentUserResolver` 从 `X-Demo-User` 读取用户，缺省用种子用户；不引入 Sa-Token（后续 change）。
- dev-lite：H2 内存库 + 本地文件存储 + 自动种子数据，`SPRING_PROFILES_ACTIVE=dev-lite` 即可启动。
- Maven Wrapper（Maven 3.9.x）+ `.mvn/jvm.config`；服务端 `Dockerfile`（多阶段构建）与 `deploy` compose 的 `app` 服务对齐（不要求本次跑通容器）。
- 更新 `AGENTS.md`：补版本控制与提交/合并纪律（每任务一提交、change 分支、完成后 `--no-ff` 合并 main、更新 main 并签出）。

## Capabilities

### New Capabilities

- `platform-foundation`: 多模块构建、统一响应与错误码、请求 ID、健康与元信息端点、domain 层框架无关性。
- `book-core`: 建书、文字讲述、照片上传、书与讲述的查询，以及 dev-lite 种子数据。

### Modified Capabilities

（无）

## Impact

- 新增 `server/` 全部代码与 `server/pom.xml`、`server/mvnw`。
- 新增 `deploy/Dockerfile.server`，`deploy/docker-compose.yml` 的 `app` 服务改为本地 build（仍可选镜像）。
- 新增 Flyway 迁移与 H2/MySQL 双兼容的 DDL 约定。
- 不触碰 `app/`（Tauri 客户端）、`docs/` 既有结论；仅在 AGENTS.md 增补流程纪律。
- 依赖新增：Spring Boot Web/Validation/Actuator/JDBC/Flyway、H2（dev-lite/test）、MySQL 驱动（runtime，按部署启用）、ArchUnit（test）、springdoc（可选，本次不加）。
