## ADDED Requirements

### Requirement: 生产配置只连接显式提供的外部数据库与密钥

系统 SHALL 在启用 `prod` profile 时从环境变量取得 MariaDB/MySQL 连接信息与 JWT 密钥，并关闭演示种子。缺少数据库密码或 JWT 密钥时启动 MUST 失败，不得回退到内存 H2、开发默认密钥或演示账号。

#### Scenario: 生产配置缺少密钥

- **WHEN** 以 `prod` profile 启动且未提供 `ECHOBOOK_DB_PASSWORD` 或 `ECHOBOOK_JWT_SECRET`
- **THEN** 启动失败并指出未解析的配置项
- **AND** 不创建或暴露任何演示账号

#### Scenario: 生产配置连接外部数据库

- **WHEN** 提供数据库 URL、账号密码和 JWT 密钥后以 `prod` profile 启动
- **THEN** 应用使用 MariaDB 驱动连接指定数据库并执行 Flyway 迁移
- **AND** 数据库中不自动出现演示账号或示例书

### Requirement: 生产照片保存在可挂载的持久目录

系统 SHALL 在 `prod` profile 下通过 `ECHOBOOK_STORAGE_ROOT` 指定照片根目录；默认 Compose MUST 将命名卷挂载到该目录，使后端容器重建后照片仍可按原字节读取。

#### Scenario: 重建后端后照片仍在

- **WHEN** 用户上传照片后删除并重建后端容器，数据库与存储卷保持
- **THEN** 同一账号仍可下载该照片且内容哈希与上传时一致

### Requirement: 默认 Compose 只启动当前真实支持的服务

默认 `docker compose up` SHALL 只包含 MySQL、后端与 Nginx 三个服务。未实现的 worker、未接入的缓存/对象存储与实验性 AI 组件 MUST 归入非默认 profile，不得在默认启动时 crash-loop 或产生与文档不符的依赖。

#### Scenario: 默认脚手架只解析受支持服务

- **WHEN** 使用有效环境变量运行默认 `docker compose config --services`
- **THEN** 只列出 `mysql`、`app`、`nginx`
- **AND** 后端和 Nginx 均等待各自依赖健康后启动

### Requirement: 自托管栈以真实请求完成最小闭环

部署文档 SHALL 提供可由默认 Compose 启动、经 Nginx 访问的验证步骤。验收 MUST 通过真实容器完成健康检查、静态首页、注册、建书、文字讲述、照片上传与回读，并验证重建应用容器后的数据持久性。

#### Scenario: 首次自托管闭环

- **WHEN** 按文档设置非默认密钥并启动默认 Compose
- **THEN** 经 Nginx 可取得前端入口与后端健康响应
- **AND** 可注册新账号、建书、写一段讲述、上传 PNG 并从鉴权接口取回相同字节
- **AND** 重启前后已有讲述、照片和元数据仍可读取
