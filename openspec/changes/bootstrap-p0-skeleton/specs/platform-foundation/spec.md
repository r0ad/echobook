# platform-foundation

## ADDED Requirements

### Requirement: 服务端多模块可构建

系统 SHALL 以 Maven 多模块工程组织，groupId 为 `io.r0ad.echobook`，编译目标为 Java 17，并通过 Maven Wrapper 固定 Maven 3.9.x 及以上版本。

#### Scenario: 干净环境构建

- **WHEN** 开发者在仓库根目录执行 `cd server && ./mvnw -B -DskipTests package`
- **THEN** 命令以 0 退出，并生成 `eb-bootstrap` 的可执行 jar

#### Scenario: 模块依赖方向合法

- **WHEN** 执行 `./mvnw -B test`
- **THEN** `eb-domain` 不依赖 Spring、MyBatis、AWS SDK 或 Web 相关库，ArchUnit 测试通过

### Requirement: 统一响应信封

所有 `/api/**` 成功响应 SHALL 使用 `{code,message,data,requestId}` 结构，`code` 为 `0` 表示成功；失败响应 SHALL 使用非 0 业务码并携带可读 `message`。

#### Scenario: 成功响应

- **WHEN** 客户端请求 `GET /api/v1/meta`
- **THEN** 响应体包含 `code=0`、`data.app`、`data.version` 与 `requestId`

#### Scenario: 参数校验失败

- **WHEN** 客户端提交缺少必填字段的建书请求
- **THEN** 返回 HTTP 400 与业务码 `EB-40001`，`message` 指出字段，`requestId` 非空

### Requirement: 请求 ID 贯通

系统 SHALL 接受客户端 `X-Request-Id`（1–64 位可打印字符）；缺省时生成 UUID，并在响应头与响应体中回传同一个值；日志上下文 SHALL 使用该值。

#### Scenario: 客户端提供请求 ID

- **WHEN** 请求头带 `X-Request-Id: demo-123`
- **THEN** 响应头与响应体的 `requestId` 均为 `demo-123`

#### Scenario: 客户端未提供请求 ID

- **WHEN** 请求未带 `X-Request-Id`
- **THEN** 响应头与响应体返回同一个非空 UUID

### Requirement: 健康与元信息端点

系统 SHALL 暴露 `GET /actuator/health` 与 `GET /api/v1/meta`，且在未连接数据库时可启动并返回健康状态。

#### Scenario: dev-lite 启动

- **WHEN** 以 `dev-lite` profile 启动应用
- **THEN** `/actuator/health` 返回 `status=UP`，`/api/v1/meta` 返回 `data.profile` 包含 `dev-lite`

### Requirement: 错误处理不泄露内部细节

系统 SHALL 把未预期异常映射为 HTTP 500 与业务码 `EB-50000`，响应中不得包含异常堆栈、SQL 或文件路径。

#### Scenario: 未预期异常

- **WHEN** 某个接口抛出运行时异常
- **THEN** 响应为 `{code:"EB-50000"}` 且不包含 `Exception`、`at io.r0ad` 等内部字符串
