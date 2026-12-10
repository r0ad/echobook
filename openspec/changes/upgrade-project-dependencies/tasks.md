# Tasks

> 本 change 不新增行为，`skip_specs: true`。每个阶段先记录基线，再做版本变更；同一套测试必须从 RED 修到 GREEN。若出现真实行为变化，先停下改规格，不在升级里顺手改行为。
>
> 分支 Ruling：保留 Orca 分支 `r0ad/升级项目依赖`，不改名为 `change/upgrade-project-dependencies`，避免破坏工作区映射。

## 0. 基线与护栏

- [x] 0.1 记录升级前基线：服务端 `cd server && ./mvnw -B verify`（期望 199 个测试通过）；前端 `cd app && pnpm install --frozen-lockfile && pnpm test && pnpm build`；Rust `cd app/src-tauri && cargo check`；Compose `docker compose --env-file .env.example -f deploy/docker-compose.yml config >/dev/null`。把每条命令的关键输出写进本 change 汇报，不提交构建产物。
- [x] 0.2 修复基线时间炸弹：`AuthAdaptersTest` 的 `NOW` 从固定 `2026-12-01` 改为当前时间减 1 分钟（7 天 TTL 已过，导致 2026-12-10 基线失败）；断言不变。验证：`cd server && ./mvnw -B -pl eb-infrastructure -Dtest=AuthAdaptersTest test` 通过。

## 1. 服务端：Spring Boot 4.2 + Jackson 3

- [x] 1.1 升级父 POM 与模块依赖：`spring-boot-starter-parent` 4.2.0、`archunit.version` 1.5.1；`eb-presentation` 的 `spring-boot-starter-web` 改 `spring-boot-starter-webmvc`；`eb-bootstrap` 的 `flyway-core` 改 `spring-boot-starter-flyway` 并保留 `flyway-mysql`；`eb-infrastructure` 的 PDFBox 升 3.0.8、jjwt 三件套升 0.13.0。验证：`cd server && ./mvnw -B -DskipTests compile` 通过（允许此步暴露 Jackson import 错误）。
- [x] 1.2 完成 Jackson 3 迁移：主代码 5 个文件与测试 11 个文件的 `com.fasterxml.jackson.databind.{ObjectMapper,JsonNode}` 改为 `tools.jackson.databind.*`；按需加入 Boot 4.2 的 `spring-boot-jackson2` 兼容模块供 `jjwt-jackson` 运行时使用；移除应用代码对 Jackson 2 的直接依赖。验证：`cd server && ./mvnw -B -DskipTests test-compile` 通过。
- [x] 1.3 迁移测试自动配置：`@AutoConfigureMockMvc` 改为 `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`；确认 `@LocalServerPort` 仍在 `org.springframework.boot.test.web.server`；处理 JUnit 6 编译/运行差异。验证：`cd server && ./mvnw -B test` 通过。
- [x] 1.4 跑全量服务端验证并修复迁移问题：处理 H2 2.5 / Flyway 12 / Jackson 3 序列化 / Spring Security 7 引起的失败；只修根因，不放宽断言、不改既有迁移脚本（除非确认上游不兼容并记录 Ruling）。验证：`cd server && ./mvnw -B verify`，测试数与基线一致或更多，全部通过。

## 2. 前端与 Tauri

- [x] 2.1 升级 `app/package.json` 并重建锁文件：Vue 3.5.47、Vite 8.4.2、Vitest 5.1.2、TypeScript 7.0.2、Pinia 4.1.0、Vue Router 5.6.1、Element Plus 2.14.9、Playwright 1.65.2、Tauri CLI/API 2.13.0、@vitejs/plugin-vue 6.1.1、vue-tsc 3.4.1、@types/node 26.6.11；增加 `packageManager: pnpm@12.28.0`。用 pnpm 12 执行 `pnpm install` 重新生成 `pnpm-lock.yaml`。验证：`cd app && pnpm install --frozen-lockfile && pnpm build` 通过；若 TS 7 与 vue-tsc 在 2 小时内无解，回退 TypeScript 6.0.3 并记录 Ruling。
- [x] 2.2 过前端单测：处理 Vitest 5 的配置/API 变化。验证：`cd app && pnpm test` 全部通过。
- [x] 2.3 处理 Pinia 4 / Vue Router 5 / Vite 8 的运行时或构建差异：只使用基础 API 的前提下修复弃用与行为变化。验证：`cd app && pnpm build && pnpm test` 通过；人工打开 `pnpm dev` 走登录与书架。
- [x] 2.4 跑 Playwright 全链与视觉基线：启动 dev-lite 后端（`cd server && ./mvnw spring-boot:run -Dspring-boot.run.profiles=dev-lite -Dspring-boot.run.arguments="--server.port=18080"`），另开终端 `cd app && pnpm e2e`；逐张检查快照 diff，仅对可解释的渲染升级更新基线。验证：`cd app && pnpm e2e` 通过。
- [x] 2.5 升级 Tauri/Rust：`cargo update` 使 tauri 到 2.13.0；`app/src-tauri/Cargo.toml` 的 `rust-version` 改为 1.92；edition 保持 2021。验证：`cd app/src-tauri && cargo check` 通过。
- [x] 2.6 对齐 Android 构建工具：以 Tauri 2.13 模板为准，AGP 9.3.1 → 9.5.2、Gradle 9.6.1 → 9.9.2，Kotlin 2.2.10 保持（模板同版本）。本工作区路径含中文，实际构建使用 ASCII `CARGO_TARGET_DIR`、统一 `ANDROID_HOME`/`ANDROID_SDK_ROOT`，并在 `gradle.properties` 加 `android.overridePathCheck=true`。验证：`pnpm tauri android build --debug` 成功，`aapt2 dump badging` 确认包名 `cn.echobook.app`、版本 0.1.0、minSdk 24、targetSdk 37。

## 3. CI、Docker 与部署

- [x] 3.1 升级 GitHub Actions 与运行时：checkout v7、setup-java v6、setup-node v7（Node 26）、pnpm/action-setup v6（pnpm 12.28.0）、reuse-action v6、gitleaks-action v3、lychee-action v2.9.0；Java 17 不变。验证：`python -c "import yaml; yaml.safe_load(open('.github/workflows/ci.yml', encoding='utf-8')); print('yaml ok')"`，并在本地重跑与 CI 等价的 `server` / `app` 命令。
- [x] 3.2 升级并固定 Docker 镜像：mysql 8.4.13、valkey 9.2.2-alpine、seaweedfs 4.57、chroma 1.5.9、nginx 1.29.8-alpine；核对 `local-ai` 的 Chroma 环境变量与启动。验证：`docker compose -f deploy/docker-compose.yml config >/dev/null`；条件允许时 `docker compose --profile local-ai up -d chroma` 并检查健康状态；失败则回退 Chroma 0.5.20 并记录 Ruling。
- [x] 3.3 更新部署文档中的镜像/版本说明（`deploy/README.md`、`docs/12-自托管部署设计.md` 中受影响处）。验证：`python scripts/check_links.py` 0 坏链。

## 4. 文档与全量验收

- [x] 4.1 同步版本事实：`docs/03-技术架构与选型.md`（Boot 4.2、Jackson 3、Vite 8、Pinia 4、Vue Router 5、JUnit 6、Flyway 12）、`docs/09-开源组件选型清单.md`（版本列与新增依赖许可证）、`openspec/config.yaml`（Stack 改 Spring Boot 4.2.x）、README/CHANGELOG/AGENTS 中受影响的版本与测试数。验证：`python scripts/check_links.py` 0 坏链。
- [x] 4.2 全量门禁：服务端 `./mvnw -B verify` 199/199；前端 `pnpm install --frozen-lockfile`、`pnpm test` 15/15、`pnpm build`、`pnpm e2e` 20/20；`cargo check`；桌面 `pnpm tauri build --no-bundle` 成功；Android debug APK/AAB 构建成功；`docker compose --env-file .env.example config` 通过；`python scripts/check_links.py` 172 文件 0 坏链；`openspec validate --strict` 通过。`reuse lint` 本机未安装，由 CI 的 `reuse-action@v6` 覆盖。
- [x] 4.3 勾选本文件全部任务，按 AGENTS.md §12 汇报；等待用户选择合并 / 保留分支 / 归档，不擅自 push 或合并。
