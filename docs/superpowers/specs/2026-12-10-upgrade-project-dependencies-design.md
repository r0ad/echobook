# 项目依赖全面升级设计（2026-12-10）

> 状态：待批准（OpenSpec propose 阶段，尚未写产品代码、未安装新依赖）。
> 关联 change：`openspec/changes/upgrade-project-dependencies/`。
> 版本事实来源：2026-12-10 实测 Maven Central、npm registry、crates.io、Docker Hub、GitHub Releases。

## 1. 背景

项目自 v0.1.0（2026-12-03）公开以来，依赖整体落后于上游：

- 服务端仍是 Spring Boot 3.5.16；上游已有 4.2.0。
- 前端锁文件是 Vite 7 / Vitest 3 / TypeScript 5.8 / Pinia 3 / Vue Router 4；上游已有 Vite 8 / Vitest 5 / TypeScript 7 / Pinia 4 / Vue Router 5。
- Tauri crate 2.12.7、CLI/API 2.12.x；上游 2.13.0。
- CI Actions 多为 v4；上游 checkout v7、setup-java v6、setup-node v7、pnpm v6。
- Docker 镜像 chroma 0.5.20、nginx 1.27、seaweedfs 3.80 明显落后。

用户在 2026-12-10 明确选择 **「全面最新（含大版本）」**。这覆盖了 `docs/03-技术架构与选型.md` 中「Spring Boot 不追 4.x」的旧约定；本次升级后必须同步修订该文档，不能代码升级、文档仍写 3.5。

## 2. 目标与非目标

**目标**

1. 服务端、前端、Tauri/Rust、Android 构建工具、CI、Docker 镜像升级到 2026-12-10 的最新稳定版或受支持的 LTS。
2. 对外行为、API 契约、数据库迁移结果、许可证边界保持不变；现有 199 个服务端测试、前端单测/构建/E2E 作为回归门禁。
3. 文档、OpenSpec 配置与版本事实同步，避免后续贡献者按旧版本开发。
4. 每个阶段独立提交、独立验证、可单独回滚。

**非目标**

- 不新增产品功能、不改数据库结构、不改 API 字段与错误码。
- 不把 Java 17 升到 21（项目硬约束）。
- MySQL 不跨到 9.x innovation 线，保留 8.4 LTS。
- 不完成 macOS/iOS 实机签名与上架（环境限制，沿用现状）。
- 不 push、不打 tag、不发布；合并与归档由用户决定。

## 3. 版本矩阵

### 3.1 服务端

| 组件 | 当前 | 目标 | 说明 |
|---|---|---|---|
| Spring Boot | 3.5.16 | **4.2.0** | Maven Central 最新稳定；Java 17 基线 |
| Spring Framework | 6.2.19 | **7.1.0** | Boot 4.2 托管 |
| Spring Security | 6.5.11 | **7.2.0** | 仅用 `spring-security-crypto` 的 BCrypt |
| Tomcat | 10.1.55 | **11.0.27** | Boot 4.2 托管 |
| Jackson | 2.21.4 | **3.1.8** | 应用代码迁移到 `tools.jackson`；Jackson 2 仅经 Boot 兼容模块供 jjwt 使用 |
| JUnit Jupiter | 5.12.2 | **6.1.3** | 包名仍为 `org.junit.jupiter` |
| Flyway | 11.7.2 | **12.11.0** | 改用 `spring-boot-starter-flyway` |
| H2 | 2.3.232 | **2.5.252** | 测试库，`MODE=MySQL` |
| MariaDB Connector/J | 3.5.8 | **3.5.11** | 采用 Boot 4.2 托管版本；不追独立 4.0.0 |
| PDFBox | 3.0.4 | **3.0.8** | 补丁升级 |
| ArchUnit | 1.4.1 | **1.5.1** | 架构约束测试 |
| jjwt | 0.12.6 | **0.13.0** | 需核对 API；序列化后端仍用 Jackson |

### 3.2 前端与 Tauri

| 组件 | 当前（锁文件） | 目标 | 说明 |
|---|---|---|---|
| Node.js | 本地 24.9.0；CI 22 | **26.15.0 LTS（Lithium）** | CI 与文档基线；本地 Node 24 仍可跑 |
| pnpm | 10.2.1；CI 10 | **12.28.0** | 重新生成 lockfile |
| Vue | 3.5.46 | **3.5.47** | 补丁 |
| Vue Router | 4.6.5 | **5.6.1** | 大版本，基础 API 未变 |
| Pinia | 3.0.4 | **4.1.0** | 大版本，`defineStore` 用法未变 |
| Element Plus | 2.14.8 | **2.14.9** | 补丁 |
| Vant | 4.10.2 | **4.10.2** | 已是最新 |
| Vite | 7.3.8 | **8.4.2** | 大版本 |
| Vitest | 3.2.7 | **5.1.2** | 大版本 |
| TypeScript | 5.8.3 | **6.0.3** | TS 7 与 vue-tsc 3.4.1 不兼容，已按预案回退 |
| vue-tsc | 3.3.14 | **3.4.1** | 当前最新；peer 要求 TypeScript >=5.0，TS 7 需实测 |
| @vitejs/plugin-vue | 6.0.11 | **6.1.1** | 支持 Vite 8 |
| @playwright/test | 1.65.1 | **1.65.2** | 补丁 |
| @tauri-apps/api | 2.12.5 | **2.13.0** | 与 crate/CLI 对齐 |
| @tauri-apps/cli | 2.12.6 | **2.13.0** | 与 crate 对齐 |
| @types/node | 24.19.2 | **26.6.11** | 与 Node 26 对齐 |
| tauri（Rust crate） | 2.12.7 | **2.13.0** | `cargo update`，另升 88 个兼容 crate |
| Rust MSRV | 1.77 | **1.92** | Tauri 2.13.0 声明 MSRV；本地 1.100.0 |
| Rust edition | 2021 | 2021 | 不随 Tauri crate 改 2024，减少无关变更 |

### 3.3 CI、Docker 与 Android

| 项 | 当前 | 目标 |
|---|---|---|
| actions/checkout | v4 | **v7** |
| actions/setup-java | v4 | **v6** |
| actions/setup-node | v4（Node 22） | **v7（Node 26）** |
| pnpm/action-setup | v4（pnpm 10） | **v6（pnpm 12.28.0）** |
| fsfe/reuse-action | v5 | **v6** |
| gitleaks/gitleaks-action | v2 | **v3** |
| lycheeverse/lychee-action | v2 | **v2.9.0** |
| mysql | 8.4 | **8.4.13**（LTS 固定补丁） |
| valkey/valkey | 8-alpine | **9.2.2-alpine** |
| chrislusf/seaweedfs | 3.80 | **4.57** |
| chromadb/chroma | 0.5.20 | **1.5.9**（1.5.10 仅有 dev 标签） |
| nginx | 1.27-alpine | **1.29.8-alpine** |
| Android Gradle Plugin | 9.3.1 | **9.5.3**（以 Tauri 2.13 模板可支持为准） |
| Kotlin Gradle Plugin | 2.2.10 | **2.5.0**（同上） |
| Gradle wrapper | 9.6.1 | **9.9.3**（同上） |

## 4. 关键决策

**D1 · 一个 change，分四个阶段。**
依赖升级横跨所有模块，但只有一个关注点，且共享 lockfile、CI 与文档。拆成多个 change 会产生多分支/多 worktree、重复审批，且阶段之间仍要串行。因此用一个 change，按「服务端 → 前端/Tauri → CI/Docker/Android → 文档与全量验收」分阶段提交；任一阶段失败可单独 revert，不影响其他阶段。

**D2 · 服务端直接上 Spring Boot 4.2.0，不留在 3.5。**
用户已明确选择含大版本升级；Boot 4.2 仍以 Java 17 为基线，满足项目硬约束。代价是要处理 starter 重组、Jackson 3、JUnit 6、Spring Security 7、Flyway 12 的迁移。

**D3 · 应用代码迁移到 Jackson 3，Jackson 2 仅保留给 jjwt。**
Boot 4 默认 Jackson 3（`tools.jackson`）。现有直接使用 Jackson 的代码只有 5 个主文件 + 11 个测试文件，且只用到 `ObjectMapper`/`JsonNode`/`readTree`/`writeValueAsString`；这些 API 在 Jackson 3 中同名、`JacksonException` 为非受检异常，迁移以改 import 为主。`jjwt-jackson` 0.13.0 仍依赖 Jackson 2，因此保留 Boot 的 `spring-boot-jackson2` 兼容模块（Boot 明确支持两者并存）；若兼容模块导致自动配置冲突，退路是改用 `jjwt-gson` + 最新 Gson（Apache-2.0），并记录 Ruling。

**D4 · 前端用 Node 26 LTS + pnpm 12，TypeScript 7 带退路。**
Node 26 已是 Active LTS；Vite 8 / Vitest 5 均支持。TypeScript 7 是原生编译器大版本，`vue-tsc` 3.4.1 理论支持，但需实际跑 `pnpm build` 验证；若 2 小时内无法解决类型检查兼容问题，回退 TypeScript 6.0.3 并记录原因与代价，不阻塞其余升级。

**D5 · Docker 镜像固定到具体稳定标签，不用浮动大标签。**
`mysql:8.4`、`nginx:stable` 这类标签会随上游漂移，无法复现。本次改为 `8.4.13`、`1.29.8-alpine` 等具体版本；升级动作显式化。MySQL 选 8.4 LTS 而非 9.7 innovation，避免把自托管用户推上短周期版本。

**D6 · Android 工具链以 Tauri 2.13 模板为准。**
`app/src-tauri/gen/android` 是 Tauri 生成物。先升级 Tauri CLI/crate，再用模板对比 AGP/Kotlin/Gradle；只有模板支持且 `assembleDebug` 通过才改，否则保留模板版本并记录原因，避免出现「Tauri 插件编译不过但版本号很新」的状态。

**D7 · Chroma 0.5.20 → 1.5.9 是可选栈升级。**
Chroma 只在 `local-ai` profile 使用，当前 Java 代码尚未直接调用。先升级镜像并校验容器启动与环境变量；若 1.x 的 `PERSIST_DIRECTORY`/API 不兼容且无法在 2 小时内解决，保留 0.5.20 并记录 Ruling。主链路不依赖 Chroma。

**D8 · 验证策略：现有测试即回归门禁。**
本次不新增产品行为。TDD 的表现是：升级前记录基线（199 个服务端测试、前端单测/构建/E2E），升级后同一套测试必须全绿；只有发现行为差异且该差异经确认合理时，才补/改测试并写明理由。禁止为了让测试通过而放宽断言。

**D9 · 分支命名 Ruling。**
AGENTS.md 约定 `change/<change-id>`；当前 Orca 工作区分支为 `r0ad/升级项目依赖`。改名会破坏 Orca 的工作区映射。决定保留现有分支名，仍然满足「一个 change = 一个分支 = 一个 worktree」；在 change 的 Rulings 中记录。

## 5. 备选方案与取舍

| 方案 | 取舍 |
|---|---|
| 保守升级（只升 patch/minor） | 风险最低，但无法解决 Boot 4 / Vite 8 / TS 7 等大版本落后；用户已否决 |
| 拆成后端/前端/基础设施三个 change | 隔离更好，但多分支、多审批、共享 lockfile 与文档仍要串行；本次采用单 change 分阶段 |
| 继续用 Jackson 2 + `spring-boot-jackson2` 全量停靠 | 改动最小，但应用代码停留在旧 JSON 栈；本次只在 jjwt 边界保留 Jackson 2 |
| 前端停在 TypeScript 6 | 更稳，但不是最新；仅作为 TS 7 阻塞时的退路 |
| MySQL 升 9.7 innovation | 版本更新，但生命周期短，不适合自托管默认；不采用 |
| Chroma 保持 0.5.20 | 最稳，但落后两个大版本；先尝试 1.5.9，失败再回退 |

## 6. 风险与缓解

| 风险 | 影响 | 缓解 |
|---|---|---|
| Spring Boot 4 starter 重组（`starter-web`→`starter-webmvc`、Flyway starter） | 编译失败 | 先 `compile`，按迁移指南逐个替换；保留 `flyway-mysql` |
| Jackson 3 序列化默认值变化 | API JSON 字段/null/日期差异 | 现有 E2E/接口测试先行；必要时用 `spring.jackson.use-jackson2-defaults=true` 过渡并记录 |
| JUnit 6 / 测试自动配置包名变化 | 测试编译失败 | `@AutoConfigureMockMvc` 改到 `org.springframework.boot.webmvc.test.autoconfigure`；其余按编译错误修 |
| H2 2.5 / Flyway 12 迁移差异 | 单测或启动失败 | 全量 `./mvnw -B verify`；不改迁移脚本，除非确认是上游不兼容并记录 |
| TypeScript 7 与 vue-tsc 不兼容 | `pnpm build` 失败 | 时间盒 2 小时；回退 TS 6.0.3，记录 Ruling |
| Vite 8 / Vitest 5 配置或插件变化 | 构建/单测失败 | 配置很小；按官方迁移说明修，必要时升级插件 |
| Pinia 4 / Router 5 行为变化 | 运行时或 E2E 失败 | 只使用基础 API；E2E 覆盖主要导航 |
| Playwright 视觉基线漂移 | E2E 快照失败 | 先看 diff，确认是渲染升级导致再 `--update-snapshots`；不盲目更新 |
| Tauri 2.13 MSRV 1.92 | 构建失败 | 本地 Rust 1.100.0 满足；`rust-version` 提到 1.92 |
| Android 工具链超出 Tauri 模板 | APK 构建失败 | 以模板为准；不通过就保留模板版本并记录 |
| 容器镜像大版本行为变化（Valkey 9、SeaweedFS 4、Chroma 1.5） | 自托管启动失败 | `docker compose config` + 逐服务启动冒烟；Chroma 可回退 |
| pnpm 12 lockfile 格式变化 | CI `--frozen-lockfile` 失败 | 本地用 pnpm 12 重新生成并提交 lockfile |

## 7. 回滚

- 每个阶段独立 commit；失败时只 revert 该阶段，lockfile 一并回退。
- 服务端回滚以 `pom.xml` + 测试为准；前端回滚以 `package.json` + `pnpm-lock.yaml` 为准；Rust 回滚以 `Cargo.toml` + `Cargo.lock` 为准。
- Docker 回滚只需把镜像标签改回旧值；不涉及数据迁移。

## 8. 批准后第一步

按 `openspec/changes/upgrade-project-dependencies/tasks.md` 的 0.1 记录基线，再进入服务端升级。任何阶段发现「必须改变对外行为才能升级」的情况，立即停下，先改规格再继续。
