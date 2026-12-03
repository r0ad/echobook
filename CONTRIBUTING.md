# 贡献指南（Contributing）

> 目标很简单：**让任何人 30 分钟内把项目跑起来，并放心把家人的讲述交给自己部署的系统。**

## 先读这三份

- [README](README.md)：项目是什么、现在能做什么
- [CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md)：我们如何对待彼此
- [GOVERNANCE.md](GOVERNANCE.md)：决策怎么做、谁能合并

## 环境准备

| 依赖 | 版本 | 说明 |
|---|---|---|
| JDK | 17 | `java -version` |
| Maven | 3.9+ | 仓库自带 `./mvnw` |
| Node.js | ≥22 | `node -v` |
| pnpm | ≥10 | `corepack enable` |
| Rust | stable | 仅桌面/移动壳需要 |
| Docker | 24+ | 可选，用于 compose 与集成测试 |
| Tauri 前置 | 见 [官方文档](https://v2.tauri.app/start/prerequisites/) | Windows 需 WebView2 + MSVC；macOS 需 Xcode CLT |

## 三步跑起来

```bash
# 1) 服务端（dev-lite：H2 + 本地磁盘，零密钥、零 GPU）
cd server
./mvnw -B verify
./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite \
  -Dspring-boot.run.arguments="--server.port=18080"

# 2) 前端（另开终端）
cd app
pnpm install
pnpm dev                 # http://127.0.0.1:5173

# 3) 登录
# demo@echobook.local / demo1234（仅 dev-lite 种子账号）
```

> 8080 在部分 Windows 机器上被系统保留，统一用 18080；接口文档见 [docs/04](docs/04-数据模型与接口契约.md)。

需要真实模型时，复制 `.env.example` 为 `.env`，填 `ECHOBOOK_LLM_BASE_URL` / `ECHOBOOK_LLM_API_KEY` / `ECHOBOOK_LLM_MODEL`，启动时显式传 `--echobook.ai.api-key=... --echobook.ai.base-url=... --echobook.ai.model=...`。**不要把密钥提交到仓库。**

## 目录速览

```text
app/                 Vue 3 + Tauri 2 客户端（Apache-2.0）
  src/views          八页界面
  src/components     统一外壳与共享组件
  src/api            REST/SSE 客户端
  src-tauri/         桌面/移动壳（Rust）
  e2e/               Playwright：登录、全链、服务器地址、视觉基线
server/              Java 17 后端（AGPL-3.0，groupId io.r0ad.echobook）
  eb-common / eb-domain / eb-application
  eb-infrastructure / eb-presentation / eb-bootstrap
deploy/              compose、Nginx、Dockerfile、Provider 模板
docs/                产品与技术文档（CC BY 4.0）
scripts/             链接检查、冒烟、Android/iOS 校验
openspec/            变更规格与归档
```

## 提交规范

- **Conventional Commits**：`feat(capture-text): 支持照片排序`、`fix(provider): 空回复重试`
- 一个 PR 只做一件事；格式化改动单独提
- 服务端提交带 `Signed-off-by`（`git commit -s`）；首次服务端贡献需签 [CLA](.github/CLA.md)，客户端只需 DCO
- 提交信息中英文均可，但同一 PR 保持一致

## PR 流程

1. 小修复可直接提；新功能先在 Issue / Discussions 对齐「要不要做」
2. Fork → 分支 `feat/xxx` 或 `fix/xxx`
3. 写代码 + 测试 + 文档
4. 本地验证：
   ```bash
   cd server && ./mvnw -B verify
   cd app && pnpm test && pnpm build
   python scripts/check_links.py
   ```
5. 提 PR，填模板：改了什么、为什么、怎么验、是否新增依赖（含 SPDX）
6. 等 1 名 maintainer approve + CI 全绿

## 测试要求

| 改动 | 必须 |
|---|---|
| 领域逻辑 | 单元测试（JUnit / Vitest） |
| API / 持久化 | 集成测试（H2 或 Testcontainers） |
| 排版/PDF | PDF 文本与页数断言 |
| 前端页面 | 组件测试 + 关键路径 Playwright |
| 提示词 | 用固定样例回归，保留出处 |

E2E 依赖 Windows + Edge（Playwright 配置 `channel: msedge`），会自行启动后端 jar 与 Vite；CI 目前只跑单测与构建。

## 文档

- 行为变化必须同步更新 `docs/` 与 `README`/`ROADMAP`
- 文档用中文；图片放 `docs/assets/`，单张 <500KB
- 文档链接必须通过 `python scripts/check_links.py`

## 许可证

- 提交即表示同意以对应目录许可证发布：`server/` AGPL-3.0、`app/` Apache-2.0、`docs/` CC BY 4.0
- 新依赖必须在 PR 写 SPDX；禁止引入 GPL/SSPL/RSAL 等与本项目不兼容的许可证（见 [docs/11](docs/11-开源项目设计.md)）
- 不要复制来源不明的代码、图片、字体、音频

## 适合第一次贡献

- `good first issue` 标签
- 文档修正（错别字、失效链接、命令跑不通）
- 安装/部署问题复现与日志补充
- 移动端样式与空态文案微调
- 示例数据（**不要**用真实家人素材；可用自己编的示例）

## 沟通

- Issue：bug / 明确的功能请求
- Discussions：想法、提问、showcase
- 安全问题：不要开公开 issue，走 [SECURITY.md](SECURITY.md)
