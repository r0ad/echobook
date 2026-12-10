# Design

## Context

当前仓库是 v0.1.0 公开预览：服务端 Java 17 + Spring Boot 3.5.16 多模块，前端 Vue 3 + Vite 7 + Element Plus/Vant，桌面壳 Tauri 2.12，CI 跑 Maven 与 pnpm，Docker Compose 提供 MySQL/Valkey/SeaweedFS/Nginx，`local-ai` profile 另有 FunASR/Chroma。

用户在 2026-12-10 选择「全面最新（含大版本）」，同时项目有三条硬约束：Java 17 不升、许可证红线不碰、对外行为不能变。版本盘点与取舍记录在 `docs/superpowers/specs/2026-12-10-upgrade-project-dependencies-design.md`。

## Goals / Non-Goals

**Goals:**

- 服务端、前端、Tauri/Rust、Android 工具链、CI、Docker 镜像升级到最新稳定版或 LTS。
- 用既有测试证明登录、建书、讲述/照片、会话 SSE、记忆、成稿、目录、PDF 预览行为不变。
- 锁文件、CI 与文档同步，之后 `Renovate`/Dependabot 能在新基线上继续工作。
- 每个阶段可独立提交、验证、回滚。

**Non-Goals:**

- 不新增功能、不改 API、不改数据库迁移、不引入商业依赖。
- 不升 Java 17、不升 MySQL 到 9.x innovation。
- 不做 macOS/iOS 实机签名或上架。
- 不在本 change 内 push、打 tag 或发布。

## Decisions

### D1 · 单 change、四阶段

按「0 基线 → 1 服务端 → 2 前端/Tauri → 3 CI/Docker/Android → 4 文档与全量验收」推进。每个任务完成后单独 commit；阶段之间不共享未完成的改动。这样既满足「一个 change = 一个分支」，又能在任一大版本卡住时保留已完成部分。

备选：拆成后端/前端/基础设施三个 change。缺点是三个 worktree、三次审批，且文档与 lockfile 仍要串行；不采用。

### D2 · 服务端迁移顺序

先改 POM 让依赖解析通过，再处理编译，再跑测试：

1. 父 POM：`spring-boot-starter-parent` 4.2.0；`archunit.version` 1.5.1。
2. `eb-presentation`：`spring-boot-starter-web` → `spring-boot-starter-webmvc`。
3. `eb-bootstrap`：`flyway-core` → `spring-boot-starter-flyway`，保留 `flyway-mysql`。
4. `eb-infrastructure`：PDFBox 3.0.8；jjwt 三件套 0.13.0；移除直接 `jackson-databind`；需要时加入 Boot 的 `spring-boot-jackson2` 兼容模块，供 `jjwt-jackson` 运行时使用。
5. 应用与测试代码：`com.fasterxml.jackson.databind.{ObjectMapper,JsonNode}` → `tools.jackson.databind.*`；`@AutoConfigureMockMvc` → `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`；`@LocalServerPort` 保持原包。
6. `application.yml` 的 `spring.jackson.default-property-inclusion: non_null` 在 Boot 4.2 仍有效（已核对配置元数据），先不动。

### D3 · Jackson 3 边界

Boot 4 默认 Jackson 3；应用代码只有 5 个主文件 + 11 个测试文件直接使用 Jackson，API 面仅 `ObjectMapper`/`JsonNode`/`readTree`/`writeValueAsString`，Jackson 3 同名且 `JacksonException` 为非受检异常，迁移以 import 为主。

`jjwt-jackson` 0.13.0 仍依赖 Jackson 2；若不管理，jjwt 的父 POM 会带进 2.12.7.1（Boot 3.5 当前会覆盖到 2.21.4，Boot 4.2 不再管理 Jackson 2）。保留 Boot 4.2 的 `spring-boot-jackson2` 兼容模块来提供受管理的 Jackson 2，不把旧传递版本放进运行时。若兼容模块引发自动配置冲突，退路是 `jjwt-gson` + 最新 Gson（Apache-2.0），并在 tasks 中记录 Ruling 与许可证登记。

### D4 · 前端升级顺序

1. `package.json` 升版本，加 `packageManager: pnpm@12.28.0`；用 pnpm 12 重新生成 lockfile。
2. `pnpm build` 先过类型检查（TS 7 + vue-tsc 3.4.1）；失败时先修配置/类型，2 小时仍无解则回退 TypeScript 6.0.3 并记录。
3. `pnpm test` 过 Vitest 5；再跑 `pnpm e2e`（需要 dev-lite 后端）过 Playwright。
4. 视觉基线只在 diff 可解释（Element Plus/Vant/Playwright 渲染升级）时更新，不盲目 `--update-snapshots`。
5. Tauri：`cargo update`、`rust-version = "1.92"`、`cargo check`；npm CLI/API 与 crate 都对齐 2.13.0。
6. Android：以 Tauri 2.13 模板为准；只升模板支持的 AGP/Kotlin/Gradle，`assembleDebug` 通过才算完成。

### D5 · CI 与 Docker

CI 只改版本，不改流水线结构：Node 26 + pnpm 12.28.0 + Java 17；Actions 升大版本后用 YAML 解析与本地等价命令验证（CI 本身要 push 才跑，本轮不 push）。

Docker 固定具体标签，避免浮动标签导致不可复现。MySQL 选 8.4.13（LTS），不选 9.7 innovation。Chroma 1.5.9 是当前可拉取的最新稳定标签（1.5.10 只有 dev tag）；它只在可选 `local-ai` profile 使用，主链路不依赖，允许失败回退。

### D6 · 验证策略与 TDD 说明

本 change 不新增行为，因此不写“先失败的新测试”。每个阶段的做法是：

1. 升级前跑基线并记录通过数（服务端 199）。
2. 改版本/改 import。
3. 跑同一套测试；编译错误或断言失败即为 RED，修到 GREEN。
4. 若测试暴露真实行为变化（而非测试写法过时），停下，先判断是否符合规格；需要改行为就另开 change，不在本 change 里“顺手”改。

### D7 · 文档与规格

- `docs/03-技术架构与选型.md`：更新 Spring Boot、Jackson、Vite、Pinia、Vue Router、JUnit、Flyway 等版本行，并把「不追 4.x」改为本次经用户决策升级到 4.2 的事实。
- `docs/09-开源组件选型清单.md`：更新版本列；若引入 Gson，补一行许可证。
- `openspec/config.yaml`：Stack 从「Spring Boot 3.5.x」改为 4.2.x。
- README/CHANGELOG/AGENTS：只改事实性版本与测试数，不写营销文案。

## Risks / Trade-offs

| 风险 | 缓解 |
|---|---|
| Boot 4 starter 重组导致编译失败 | 按迁移指南逐项替换；先 `compile` 再 `verify` |
| Jackson 3 默认值改变 API 输出 | 现有接口/E2E 先行；必要时 `spring.jackson.use-jackson2-defaults=true` 过渡并记录 |
| JUnit 6 / 测试注解包名变化 | 按编译错误改 import；不改测试语义 |
| H2 2.5 / Flyway 12 迁移差异 | 全量 `verify`；不改既有迁移脚本，除非确认上游不兼容 |
| TS 7 与 vue-tsc 不兼容 | 时间盒 2 小时，回退 TS 6.0.3 并记录代价 |
| Pinia 4 / Router 5 行为变化 | 只用基础 API；E2E 覆盖导航与登录 |
| Playwright 视觉基线漂移 | 先审 diff，再更新快照 |
| Tauri 2.13 MSRV 1.92 | 本地 Rust 1.100 满足；`rust-version` 同步 |
| Android 工具链超出 Tauri 模板 | 模板优先；不通过则保留并记录 |
| Chroma 1.5 环境变量/API 不兼容 | 可选栈；失败保留 0.5.20 并记录 |
| pnpm 12 lockfile 变化 | 用 pnpm 12 重新生成并提交 |

## Rulings

- **保留 Orca 分支名** `r0ad/升级项目依赖`，不改为 `change/upgrade-project-dependencies` — 改名会破坏 Orca 工作区映射；仍满足一个 change 一个分支一个 worktree — 代价是分支名与 AGENTS 约定不一致，已在汇报中说明。
- **一个 change 承载四阶段** — 共享 lockfile/文档，拆分会重复审批且仍串行 — 代价是单个 change 较大，靠逐任务 commit 控制回滚粒度。
- **不新增行为测试** — 升级不改变行为，既有 199 个测试与前端 E2E 是回归门禁 — 代价是若测试覆盖不足，行为变化可能漏网；因此任何测试失败都必须查根因，不得放宽断言。
- **Spring Boot 跨到 4.2** — 用户 2026-12-10 明确选择含大版本升级，覆盖 `docs/03` 旧约定 — 代价是 Jackson 3 / JUnit 6 / Security 7 迁移成本，需同步文档。
- **JWT 基线时间炸弹由 main 的正确修复收敛** — 本 change 先临时把 `NOW` 改为当前时间减 1 分钟；合并时 main 的 `fix-jwt-clock-verification` 已让 `JjwtTokenService` 使用注入时钟，最终恢复固定 `NOW`，临时修法在合并后提交 `906c26a` 收敛 — 代价是历史多一次 revert 提交，但保留了确定性测试。
- **TypeScript 7 回退到 6.0.3** — `vue-tsc@3.4.1` 仍通过 `typescript/lib/tsc` 加载编译器，而 TypeScript 7 的 native 包不再导出该子路径，`pnpm build` 直接报 `ERR_PACKAGE_PATH_NOT_EXPORTED`；保留 `vue-tsc@3.4.1`，TypeScript 固定 `~6.0.3` — 代价是暂不享受 TS 7 的原生编译速度，等 `vue-tsc` 适配后再升。
- **Android 构建使用 ASCII 目标目录** — 当前工作区路径含中文，NDK `ld.lld` 无法打开非 UTF-8 的 version script，AGP 也拒绝非 ASCII 路径；构建时设 `CARGO_TARGET_DIR` 到 ASCII 临时目录，并在 `gradle.properties` 加 `android.overridePathCheck=true` — 代价是本地构建命令需带环境变量；CI/纯 ASCII 路径不受影响，`overridePathCheck` 只关闭路径检查。
- **未执行容器运行冒烟** — 本机 Docker daemon 未启动；已用 `docker compose config` 与 Docker Hub 标签可拉取校验替代 — 代价是 Chroma 1.5.9 / Valkey 9 / SeaweedFS 4.57 的运行时兼容性未实测，首次 `--profile local-ai` 启动需复核。
