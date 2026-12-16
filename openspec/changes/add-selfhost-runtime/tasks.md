# Tasks

## 1. 生产 profile

- [x] 1.1 先加后端配置回归测试：绑定 prod 配置时默认种子关闭、必需密钥占位符无默认值、存储根目录可由环境覆盖；用测试内 H2 覆盖数据库字段使上下文可启动，验证没有演示用户（`cd server && ./mvnw.cmd -q -pl eb-bootstrap -am -Dtest=SelfHostProfileTest -Dsurefire.failIfNoSpecifiedTests=false test`）。
- [x] 1.2 增加 `application-prod.yml` 使配置测试通过，并验证缺少密码/密钥时启动失败。`SelfHostProfileTest` 2 项、`ProdEnvironmentRequirementsTest` 3 项通过；重新打包后分别缺少 `ECHOBOOK_DB_PASSWORD` 或 `ECHOBOOK_JWT_SECRET` 的真实进程以退出码 1 结束，错误只列缺失变量名，不回显密钥。

## 2. 默认 Compose 运行时

- [x] 2.1 调整 Compose：默认服务仅 `mysql`、`app`、`nginx`；使用 MariaDB URL、持久 `uploads` 卷、curl 健康检查、健康依赖；未接入组件不再提供虚假服务占位。`docker compose ... config --quiet` 退出码 0，`config --services` 仅输出三项。
- [x] 2.2 更新 `.env.example`、部署说明与路线图，明确默认自托管能力、密钥准备及实验服务边界。`deploy/README.md` 以“当前真实支持”表列出默认三服务、MySQL/`uploads` 持久化与未接入组件；`ROADMAP.md` 勾选自托管最小闭环而不宣称全部未来能力。

## 3. 真实容器验收

- [x] 3.1 在独立 Compose 项目与高位端口构建并启动默认栈，记录 `/api/v1/meta` 与前端入口经 Nginx 返回成功。项目 `echobook-selfhost-e2e`、`HTTP_PORT=18095`；真实构建 `ghcr.io/echobook/server:dev`、`ghcr.io/echobook/web:dev` 成功，健康依赖等待退出码 0，mysql/app 健康、nginx 运行；`/api/v1/meta` 200 且 `profile=["prod"]`，根路径与深路由均经 Nginx 返回 SPA HTML。
- [x] 3.2 用真实 HTTP 完成注册、建书、文字讲述、PNG 上传与字节回读；删除并重建 app 后再次读取讲述与照片确认持久；记录报告和环境变量清理。完整栈 `down` 后重启：演示账号登录返回 400 且无令牌；新账号注册成功；建书 201、讲述 201、PNG 上传 201、下载 200 且 SHA-256 一致；再次 `docker rm -f` app 并由 Compose 重建后，讲述内容与照片字节仍一致且命名卷有 1 个原图文件；Edge 无头实测经 Nginx 登录、书卡可见、刷新后仍可见且无页面错误。配置仅存于临时目录，收尾删除测试栈/卷/临时凭据。

## 4. 全量验证与交付

- [x] 4.1 后端全量 verify、OpenSpec strict、Compose config 校验通过；勾选任务、同步验收记录，在变更分支提交（不合并、不推送）。`mvnw.cmd -B verify`：300 项、0 失败、BUILD SUCCESS；`openspec validate add-selfhost-runtime --strict` 有效；Compose config 退出码 0 且仅三服务；完整证据与清理记录见 [verification.md](verification.md)。
