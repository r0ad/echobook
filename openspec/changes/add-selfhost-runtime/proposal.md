# Proposal

## Why

`deploy/docker-compose.yml` 目前只是部署设计稿：`prod` profile 没有数据库与环境映射，后端默认仍连接内存 H2 并写入演示种子；照片落在容器临时层；默认还会启动尚未实现的 worker 与未使用的缓存、对象存储。照现有文档启动得不到一个可注册、可保存照片、重启不丢数据的自托管站点。本轮把默认 Compose 收敛到真实受支持的运行链路并用真实容器验收。

## What Changes

- 增加后端 `prod` 配置：通过环境变量连接外部 MySQL 兼容数据库（仓库已带 MariaDB 驱动与 Flyway MySQL 模块），缺关键密钥时启动失败；不启用演示种子。
- 生产照片保存到可配置的持久目录，由 Compose 命名卷挂载；重建容器后照片字节仍可读取。
- 默认 Compose 只启动已验证的 MySQL、后端与 Nginx（前端静态资源）；未实现或未被当前代码使用的服务移入明确的实验 profile，不参与默认启动。
- 修正后端健康检查命令与 Nginx 对后端的健康依赖，提供可复制的生产环境变量示例和部署说明。
- 验证真实构建的容器：健康、前端入口、注册/登录、建书、写讲述、上传并回读照片、重启后端与 MySQL 后数据仍在，以及关停清理。

## Capabilities

### New Capabilities

- `selfhost-runtime`: 生产容器运行时的数据库与密钥来源、持久照片存储、默认服务边界以及自托管端到端验收。

### Modified Capabilities

## Impact

- 后端：新增 `application-prod.yml` 与配置回归测试；不改业务接口和数据库结构。
- 部署：调整 Compose 默认栈、卷、健康检查、环境变量示例与部署说明。
- 兼容性：既有 dev-lite、H2 测试及本地开发不变；prod 不再默认创建演示账号。
- 非目标：不实现 Valkey/SeaweedFS 集成、后台 worker、对象存储、TLS 证书自动签发或多副本高可用；这些服务不以默认可运行能力对外宣传。
