# 自托管部署

默认 Compose 是一条已验证的最小闭环：**MySQL + Spring Boot 后端 + Nginx（静态前端与 `/api`、`/s` 反向代理）**。前后端镜像都由本仓库 Dockerfile 本地构建，不要求预先发布镜像。

## 当前真实支持

| 能力 | 状态 |
|---|---|
| 邮箱注册、登录、建书、文字讲述、照片上传与原图读取 | 可用，数据在 MySQL 与 `uploads` 命名卷 |
| 前端页面、SPA 路由回退、`/api/` 与 `/s/` 反代 | 由 Nginx 提供 |
| 配置缺失快速失败 | `prod` profile 必须提供数据库密码与 JWT 密钥，且不会创建演示账号 |
| Valkey、SeaweedFS/S3、媒体/AI/印刷 worker、本地大模型 | 路线图中，尚未接入后端；默认 Compose **不启动**这些服务 |
| TLS 自动签发、多副本、备份自动化 | 未实现；生产请在外层反向代理终止 HTTPS 并自行备份 |

`deploy/env.providers.example` 是后续 provider 选型的占位说明，当前不会被默认 Compose 或 `prod` profile 读取。`nginx/echobook.conf` 只用 HTTP，证书目录与 TLS 注释是后续接入示例。

## 文件

| 文件 | 作用 |
|---|---|
| `docker-compose.yml` | 默认仅 `mysql`、`app`、`nginx`；`uploads` 卷挂到 `/app/data/uploads` |
| `Dockerfile.server` | 后端多阶段构建（Maven → JRE 17） |
| `Dockerfile.web` | 前端多阶段构建（Node 24 + pnpm → Nginx） |
| `nginx/echobook.conf` | 反代、SSE 不缓冲、上传大小限制与 SPA 回退 |
| `../.env.example` | 默认自托管需要与可选的环境变量示例 |

## 快速开始

要求：Docker Engine 与 Compose v2，首次构建能拉取 Maven、Node、Nginx、JRE、MySQL 基础镜像并下载构建依赖。

```bash
cp .env.example .env
# 编辑 .env：设置 ECHOBOOK_DB_PASSWORD、ECHOBOOK_DB_ROOT_PASSWORD、ECHOBOOK_JWT_SECRET
# 如需非 80 端口，设置 HTTP_PORT。不要提交 .env。
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build
docker compose --env-file .env -f deploy/docker-compose.yml ps
curl -fsS "http://localhost:${HTTP_PORT:-80}/api/v1/meta"
```

浏览器访问 `http://localhost:${HTTP_PORT:-80}`。首次注册请直接在页面创建账号；`prod` profile 不提供演示邮箱或口令。MySQL 默认不发布宿主机端口，只在 Compose 网络内供后端连接。

停止但保留数据：

```bash
docker compose --env-file .env -f deploy/docker-compose.yml down
```

后端容器可随时重建，数据不会随容器删除而丢失：

```bash
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build --force-recreate app
```

## 数据与升级注意

- 命名卷默认是 `<compose-project>_mysql-data` 与 `<compose-project>_uploads`；`down -v` 会永久删除它们。升级或迁移前请先备份 MySQL 与照片卷。
- `MYSQL_PASSWORD`、`MYSQL_ROOT_PASSWORD` 只在空的数据目录首次初始化时生效；已有卷上改 `.env` 不会自动改数据库密码，需要先通过 MySQL 管理账号修改密码再更新 `.env`。
- 本次验证仅覆盖**显式设置的非默认密钥**与包内已有照片。旧版本若曾把照片放在容器可写层，切换到新 Compose 前应先导出备份。
- `.env` 已被 gitignore；不要把真实密码、JWT 密钥或邮箱账号写进提交、镜像或日志。
- 走 HTTPS 时由你自己的可信反向代理提供证书并转发到本栈的 `nginx` 端口，同时按实际访问来源设置 `ECHOBOOK_CORS_ALLOWED_ORIGINS`。

更长期的部署背景与尚未实现的能力见 [自托管部署设计](../docs/12-自托管部署设计.md)，以本文件的“当前真实支持”表为准。
