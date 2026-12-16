# Verification

## 2026-12-16 · 隔离 MySQL 8.4 冒烟

- 环境：临时 MySQL 8.4.13 容器，空库 `echobook`；从 `change/add-audit-log` 构建的可执行 JAR 以 `dev-lite` 配置启动，仅通过启动参数覆盖数据源 URL、驱动、账号、密码和上传目录。
- 连接注意：默认配置面向 H2；连 MariaDB 驱动连接 MySQL 8.4 时同时指定 `org.mariadb.jdbc.Driver` 与 `allowPublicKeyRetrieval=true`。该设置属于本地验收启动参数，不改变默认 H2 开发配置。
- 结果：应用成功启动；Flyway 8 个迁移全部成功，版本 8 为 `audit log`；`eb_audit_log` 表存在且实际落库两条记录。

## 冒烟步骤与观察

1. 通过真实 HTTP 注册一个临时测试账号，随后提交一次正确密码和一次错误密码；错误密码返回 401。
2. 使用正确登录取得令牌，请求 `GET /api/v1/audit-logs?limit=20`：返回 2 条，依次为 `auth.login_failed`（`detail.reason=invalid_credentials`）和 `auth.login_succeeded`。响应仅含记录 ID、动作、归属主体、允许的详情与创建时间，不含邮箱、密码、令牌、IP 或浏览器标识。
3. 直接查询 MySQL：`eb_audit_log` 两条记录的动作与详情一致，均有归属主体，并保存了来源 IP 与浏览器标识（字段非空）；API 仍只返回裁剪后的投影。
4. 该次运行是隔离环境中的本地验收；生产部署时区、长期保留与多实例并发清理未由本次冒烟覆盖。
