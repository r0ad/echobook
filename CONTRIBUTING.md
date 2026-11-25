# 贡献指南（Contributing）

> 谢谢你想帮这个项目。目标很简单：**让任何人 30 分钟内跑起来，并放心把家人的声音交给自己部署的系统。**

## 先读这三份

- [README](README.md)：项目是什么、为什么开源
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)：我们如何对待彼此
- [GOVERNANCE.md](GOVERNANCE.md)：决策怎么做、谁能合并

## 环境准备

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 17 | `java -version` |
| Maven | 3.9+ | 或用 `./mvnw` |
| Node.js | 22 LTS | `node -v` |
| pnpm | 9+ | `corepack enable` |
| Rust | stable | 桌面/移动壳；`rustup target add aarch64-linux-android` 等按需 |
| Docker | 24+ | 集成测试与本地依赖 |
| Tauri 前置 | 按 [官方文档](https://v2.tauri.app/start/prerequisites/) | Windows 需 WebView2 + MSVC；macOS 需 Xcode CLT |

## 三步跑起来

```bash
# 1) 后端（零密钥、零 GPU、内存数据库 + Mock ASR/LLM）
./mvnw -pl eb-bootstrap spring-boot:run -Dspring-boot.run.profiles=dev-lite

# 2) 前端
corepack enable && pnpm install
pnpm dev:web          # 长辈讲述 / 扫码播放
pnpm dev:desktop      # 桌面端（需 Rust）

# 3) 示例数据（dev-lite 专用接口）
curl -X POST http://localhost:8080/api/v1/dev/seed-demo   # 10 篇故事 + 音频 + 照片
```

打开 `http://localhost:5173`，用 `demo@echobook.local` / `demo1234` 登录（仅 dev-lite）。

需要真实 ASR/LLM 时，复制 `.env.example` 为 `.env`，填 `ECHOBOOK_LLM_BASE_URL` 与 `ECHOBOOK_ASR_BASE_URL`；**不要把密钥提交到仓库**。

## 目录速览

```
app/        客户端 monorepo（Apache-2.0）
  apps/       shell / mobile / desktop / web / admin
  packages/   core / ui / platform / book-renderer
  src-tauri/  壳与自研插件（recorder 等）
server/     Java 后端（AGPL-3.0，groupId io.r0ad.echobook）
  eb-domain / eb-application / eb-infrastructure / eb-presentation
  eb-{media,ai,print}-worker
deploy/     docker compose / 备份 / k8s
docs/       设计与文档（CC BY 4.0）
```

## 提交规范

- **Conventional Commits**：`feat(recorder): 支持暂停续录`、`fix(print): 修正页码偏移`
- 一个 PR 只做一件事；格式化改动单独提
- 提交信息用中文或英文均可，但同一 PR 保持一致
- 服务端提交必须带 `Signed-off-by`（`git commit -s`）
- 服务端首次贡献需签署 [CLA](.github/CLA.md)（机器人会提示），客户端只需 DCO

## PR 流程

1. 先在 Issue / Discussions 里对齐「要不要做」（小修复可直接提）
2. Fork → 分支 `feat/xxx` 或 `fix/xxx`
3. 写代码 + 测试 + 文档
4. 本地跑：`pnpm lint && pnpm test`、`./mvnw verify`
5. 提 PR，填模板：改了什么、为什么、怎么验、许可证（新增依赖必填）
6. 等 1 名 maintainer approve + CI 全绿

## 测试要求

| 改动 | 必须 |
|---|---|
| 领域逻辑 | 单元测试（JUnit / Vitest） |
| API | 集成测试（Testcontainers） |
| 排版/PDF | 固定样书快照，PDF 文本 + 像素双比对 |
| 录音插件 | 真机手工验证记录（机型/系统/时长/中断场景） |
| 前端页面 | 组件测试 + 关键路径 Playwright |
| 提示词 | 金标集回归（见 docs/05 §10） |

## 文档

- 新增/修改行为必须同步更新 `docs/`
- 设计决策写 ADR：`docs/adr/NNNN-title.md`
- 文档用中文；面向国际的 README/教程可加英文
- 图片放 `docs/assets/`，单张 <500KB，优先 WebP

## 许可证

- 提交即表示你同意以对应目录的许可证发布（`server/` AGPL-3.0、`app/` Apache-2.0、`docs/` CC BY 4.0）
- 新依赖必须在 PR 里写 SPDX 标识；禁止引入 GPL/SSPL/RSAL（见 [docs/11 §3](docs/11-开源项目设计.md#3-许可证兼容性红线)）
- 不要复制来源不明的代码、图片、字体、音频

## 好的第一贡献

- 找 `good first issue` 标签
- 文档修正（错别字、失效链接、示例跑不通）非常欢迎
- 翻译（英文/繁中）走 `docs/i18n/`，用 Weblate 流程
- 示例数据：如果你愿意贡献一段自己讲的故事（授权用于 demo），请读 `fixtures/README.md`

## 沟通

- Issue：bug / 明确的功能请求
- Discussions：想法、提问、showcase
- 微信/Discord：见 README 徽章区（M1 开放）
- 安全问题：不要开公开 issue，走 [SECURITY.md](SECURITY.md)

## 致谢

每个 release 的 `CONTRIBUTORS.md` 会列出贡献者；首次合并 PR 会收到项目贴纸（如果愿意留地址）。
