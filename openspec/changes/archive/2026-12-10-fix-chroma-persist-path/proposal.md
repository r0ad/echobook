# Proposal

## Why

把 Chroma 从 0.5.20 升到 1.5.9 后，冒烟发现 1.x 的默认持久化路径是 `/data`（容器日志：`persist_path: "/data"`，`Saving data to: /data`），而 `deploy/docker-compose.yml` 仍把 `chroma-data` 挂到 0.5.x 的 `/chroma/chroma`，并设置 `IS_PERSISTENT` / `PERSIST_DIRECTORY` 等 1.x 不再读取的环境变量。结果是容器能启动，但 `local-ai` 的自托管数据没有落到卷里，容器重建即丢失。

这是依赖升级冒烟发现的部署配置缺陷，需要一个小 hotfix 修正，避免把「看起来能跑、实际不持久」的状态带到发布。

## What Changes

- `deploy/docker-compose.yml` 的 `chroma` 服务：
  - 卷挂载从 `chroma-data:/chroma/chroma` 改为 `chroma-data:/data`。
  - 移除 1.5.9 不再使用的 `IS_PERSISTENT`、`PERSIST_DIRECTORY`；`ANONYMIZED_TELEMETRY` 也移除（1.5.9 默认输出 `No telemetry is configured.`）。
- 如文档提到 Chroma 数据目录，同步改为 `/data`。

## Capabilities

无。这是部署配置修正，不改变应用 API、数据模型或产品行为；`.openspec.yaml` 设置 `skip_specs: true`。

## Impact

- `deploy/docker-compose.yml`
- 可能涉及 `docs/12-自托管部署设计.md` 的 Chroma 数据目录说明
- 无代码、无 API、无数据库迁移变更
- 验证方式：用独立 compose 项目名 `echobook-smoke` + 备用宿主机端口启动 `mysql/valkey/seaweedfs/chroma`，确认四个容器健康、Chroma 日志写入 `/data`，且 `echobook-smoke_chroma-data` 卷内有数据。
