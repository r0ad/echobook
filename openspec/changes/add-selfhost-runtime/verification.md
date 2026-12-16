# 自托管最小闭环验收记录

- 日期：2026-12-16
- 分支：`change/add-selfhost-runtime`
- 目标：证明仓库当前代码能用默认 Docker Compose 启动真实后端、MySQL 与 Nginx，并安全持久化一个家庭用户的书、文字和原始照片。
- 边界：不等同于语音、外部 LLM、向量检索、对象存储、印刷或 TLS 自动签发已可用。验收实例的 `/api/v1/meta` 显示 `ai.mode=stub`。

## 1. 配置与构建

| 检查 | 结果 |
|---|---|
| `docker compose -f deploy/docker-compose.yml config --quiet` | 退出码 0；服务为 `mysql,app,nginx` |
| 必需变量静态缺失 | 由 `ProdEnvironmentRequirementsTest` 覆盖数据库密码、JWT 密钥、空白值、齐全值四类边界 |
| 镜像构建 | 在仓库根执行 `docker compose ... build --progress=plain`，退出码 0；构建出后端与 Web 镜像 |
| 前端产物 | Web 镜像内 `pnpm build` 成功，Nginx 从 `/usr/share/nginx/html` 提供静态文件 |

本机访问 Docker Hub 元数据不稳定，使用已有可达镜像源拉取同一组基础镜像并在本地以 Dockerfile 所需名称构建；仓库没有写死镜像源。真实启动时发现 MySQL 8.4 默认认证插件与 MariaDB 驱动在非 TLS 容器网络下需要获取 RSA 公钥，已在 Compose 的 JDBC URL 加入 `allowPublicKeyRetrieval=true`，随后应用健康。

## 2. 真实运行时

使用独立 Compose 项目 `echobook-selfhost-e2e`、临时环境文件和高位端口 `18095`，没有占用开发默认端口或已有数据卷。凭据只为一次性随机测试值，未写入仓库。

- `docker compose ... up -d --no-build --wait` 退出码 0。
- `mysql` 健康，`app` 健康，`nginx` 运行并把宿主机 `18095` 映射到容器 80。
- `GET /api/v1/meta` 经 Nginx 返回 HTTP 200，响应中 `profile=["prod"]`、`ai.mode=stub`。
- `/` 与 `/books/example` 经 Nginx 返回 HTTP 200 HTML，前端 SPA 载荷存在，深路由由回退规则处理。

## 3. 生产安全

- 演示账号 `demo@echobook.local` 经公网入口尝试登录返回 HTTP 400，响应无令牌。
- 重新注册唯一测试账号返回成功并取得 JWT；初始书架为空，证明没有自动带入演示书。
- 打包后的真实进程以 `prod` 启动，仅缺少 `ECHOBOOK_DB_PASSWORD` 或仅缺少 `ECHOBOOK_JWT_SECRET` 时退出码均为 1。异常只列缺失变量名，不打印其值。

## 4. 业务与持久化

所有请求经 Nginx 的 `/api/v1` 反向代理，使用实际注册/登录令牌。

1. 新建书返回 HTTP 201，标题为「自托管验收：山茶花」。
2. 新增一段有实际内容的文字讲述返回 HTTP 201；过短内容会按业务规则返回 HTTP 400，不写入。
3. 上传 68 字节 PNG 返回 HTTP 201；带令牌下载返回 HTTP 200，下载 SHA-256 与原文件一致。
4. 执行 `docker compose ... down` 后重新 `up -d --no-build --wait`，退出码 0；重新读取书、讲述、照片列表成功，照片 SHA-256 仍一致，证明 MySQL 数据与 `uploads` 命名卷跨越完整栈重建保留。
5. 随后强制删除并仅重建 `app` 容器，文字讲述内容仍一致，原图下载 HTTP 200 且 SHA-256 一致；应用容器内 `uploads` 卷存在原图文件。
6. Edge 无头浏览器经 Nginx 加载生产前端：用真实注册账号登录，书架显示新建书；刷新页面后书卡仍可见，页面错误数为 0。

## 5. 自动化与收尾

| 命令/检查 | 结果 |
|---|---|
| `server/mvnw.cmd -B verify` | 退出码 0；6 个模块汇总共 300 项测试，Failures 0、Errors 0；`BUILD SUCCESS` |
| `SelfHostProfileTest` / `ProdEnvironmentRequirementsTest` | 2 项 / 3 项通过 |
| `openspec validate add-selfhost-runtime --strict` | `Change 'add-selfhost-runtime' is valid` |
| `git diff --check` | 退出码 0 |

验收后执行 `docker compose -p echobook-selfhost-e2e ... down -v --remove-orphans`，确认测试项目剩余容器 0、剩余卷 0；删除临时目录中的环境文件、令牌和测试素材，未留下运行中的验收进程。单元测试、镜像构建缓存与本地镜像可复用，但不含真实用户数据。
