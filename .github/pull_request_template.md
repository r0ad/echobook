## 这个 PR 做了什么

<!-- 一句话说明；关联 issue：Closes #123 -->

## 类型

- [ ] 功能
- [ ] 修复
- [ ] 文档
- [ ] 重构 / 性能
- [ ] 构建 / CI
- [ ] 其他

## 影响面

- [ ] 服务端（AGPL）
- [ ] 客户端（Apache-2.0）
- [ ] 文档（CC BY 4.0）
- [ ] 部署 / 配置
- [ ] 数据库迁移（需要评审）

## 怎么验证

<!-- 命令、截图、录屏；四端改动请注明测了哪些 -->

```bash
# 例如
pnpm -w lint && pnpm -w test
./mvnw -q verify
```

## 检查清单

- [ ] 已读 [CONTRIBUTING.md](../CONTRIBUTING.md)
- [ ] 提交信息符合 Conventional Commits
- [ ] 新增文件带 SPDX 头（或已登记 `REUSE.toml`）
- [ ] 没有引入 GPL/SSPL 等不兼容依赖（跑过 `reuse lint`）
- [ ] 涉及用户可见文案 → 已更新 `docs/10-文案库与交互脚本.md`
- [ ] 涉及 API/数据 → 已更新 `docs/04` 与 OpenAPI
- [ ] 涉及隐私/数据 → 已评估并更新 `docs/07`
- [ ] 添加/更新了测试
- [ ] 未提交密钥、真实用户数据、未脱敏日志

## 备注

<!-- 取舍、遗留 TODO、需要 reviewer 重点看的地方 -->
