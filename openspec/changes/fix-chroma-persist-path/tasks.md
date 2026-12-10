# Tasks

> 这是依赖升级冒烟发现的部署配置 hotfix；`skip_specs: true`，不改应用行为。

## 1. 修正 Chroma 持久化路径

- [x] 1.1 修改 `deploy/docker-compose.yml`：`chroma` 卷改为 `chroma-data:/data`，移除 `IS_PERSISTENT`、`PERSIST_DIRECTORY`、`ANONYMIZED_TELEMETRY`。验证：`docker compose --env-file .env.example -f deploy/docker-compose.yml config` 通过。
- [x] 1.2 用独立项目名与备用端口跑冒烟：`docker compose -p echobook-smoke --env-file .env.example -f deploy/docker-compose.yml --profile local-ai up -d mysql valkey seaweedfs chroma`，其中 `ECHOBOOK_DB_PORT=13306`、`ECHOBOOK_VALKEY_PORT=16379`、`ECHOBOOK_S3_PORT=18333`、`ECHOBOOK_S3_GRPC_PORT=18889`。验证：四个容器均 healthy/running；`logs chroma` 出现 `Saving data to: /data`；挂载目标为 `/data`；`/api/v2/heartbeat` 返回心跳；卷内出现 `chroma.sqlite3`；MySQL `mysqld is alive`、Valkey `PONG`、SeaweedFS 返回 leader JSON。
- [x] 1.3 清理冒烟环境：`docker compose -p echobook-smoke ... down -v`；`docs/12` 未提到 Chroma 数据目录，无需改。验证：`python scripts/check_links.py` 0 坏链。
