# 自托管部署（设计稿）

> ⚠️ 当前是 **v0.1 设计阶段**：本目录的 compose 与镜像名是部署设计，镜像要到 M1 才会发布。
> 现在运行 `docker compose up` 会在拉取镜像处失败，这是预期行为。
> 完整说明见 [docs/12-自托管部署设计.md](../docs/12-自托管部署设计.md)。

## 文件

| 文件 | 作用 |
|---|---|
| `docker-compose.yml` | 单机 Compose：MySQL / Valkey / SeaweedFS / app / nginx；`--profile local-ai` 加 FunASR + Chroma；`--profile print` 加排版 worker |
| `nginx/echobook.conf` | 反向代理：SSE 不缓冲、上传 512m、安全头；含 TLS 注释模板 |
| `nginx/certs/` | 放 `fullchain.pem` / `privkey.pem`（不提交，已 gitignore） |

## 快速开始（M1 之后）

```bash
cp .env.example .env      # 填数据库/S3/JWT/模型 Key
mkdir -p deploy/nginx/certs
docker compose -f deploy/docker-compose.yml --profile local-ai up -d
docker compose -f deploy/docker-compose.yml logs -f app
# 打开 http://localhost
```

## 最小资源

| 家庭数 | 配置 |
|---|---|
| ≤ 50 | 2C4G |
| 200 | 4C8G |
| 500 | 8C16G |

FunASR（CPU 版 SenseVoice）额外占 2–4G；无需 GPU。

## 备份

```bash
# 数据库
docker compose exec mysql mysqldump -uroot -p"$MYSQL_ROOT_PASSWORD" --single-transaction echobook | gzip > backup/db-$(date +%F).sql.gz
# 对象存储（SeaweedFS 数据卷）
docker run --rm -v echobook_seaweed-data:/data -v "$PWD/backup:/backup" alpine \
  tar czf /backup/objects-$(date +%F).tar.gz -C /data .
```

恢复演练每季度一次；密钥（`.env`）不进备份，单独保管。

## 升级

```bash
git pull            # 或下载 release
docker compose pull
docker compose up -d
docker compose logs -f app   # Flyway 迁移日志
```

Flyway 迁移只前滚；回滚 = 回旧镜像 + 从备份恢复（迁移不自动回退）。
