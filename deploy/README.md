# 自托管部署

`docker-compose.yml` 用本地 Dockerfile 构建前后端镜像，不依赖任何预发布镜像；数据库、对象存储、缓存都在 compose 内。

> 当前范围：**前端 + 后端 + 依赖**（MySQL / Valkey / SeaweedFS / Nginx）。`deploy/Dockerfile.web` 多阶段构建 Vue 3 应用并由 Nginx 托管（SPA 路由回退到 `index.html`，`/api/` 与 `/s/` 仍反向代理到后端）；worker 容器仍在路线图上。

## 文件

| 文件 | 作用 |
|---|---|
| `docker-compose.yml` | 单机 Compose：MySQL / Valkey / SeaweedFS / app / Nginx；`--profile local-ai` 加 FunASR + Chroma；`--profile print` 加排版 worker |
| `Dockerfile.server` | 后端多阶段构建（Maven → JRE 17） |
| `Dockerfile.web` | 前端多阶段构建（Node 24 + pnpm → Nginx） |
| `nginx/echobook.conf` | 反向代理：SSE 不缓冲、上传 512m、安全头；含 TLS 注释模板 |
| `env.providers.example` | LLM/ASR/Embedding/TTS 的 local/cloud 配置模板 |
| `nginx/certs/` | 放 `fullchain.pem` / `privkey.pem`（不提交，已 gitignore） |

## 快速开始

```bash
cp .env.example .env       # 至少改数据库密码、JWT secret
docker compose --env-file .env -f deploy/docker-compose.yml up -d --build
```

首次构建会编译后端，约 5–10 分钟。启动后：

```bash
curl http://localhost:18080/api/v1/meta
```

需要本地 AI 时加 `--profile local-ai`；需要排版 worker 时加 `--profile print`（worker 仍在开发中）。

## 注意

- `.env` 已被 gitignore；不要提交真实密钥。
- Nginx 目前只反代 `/api/` 与短链；前端构建产物如何托管见 [docs/12](../docs/12-自托管部署设计.md)。
- 备份、升级、排障与资源估算见 [docs/12](../docs/12-自托管部署设计.md)。
