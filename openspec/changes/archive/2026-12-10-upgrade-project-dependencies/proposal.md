# Proposal

## Why

回声册 v0.1.0 的依赖整体落后于上游：服务端停在 Spring Boot 3.5.16，前端停在 Vite 7 / Vitest 3 / TypeScript 5.8 / Pinia 3 / Vue Router 4，Tauri crate 2.12.7，CI Actions 多为 v4，Docker 里还有 chroma 0.5.20、nginx 1.27、seaweedfs 3.80。继续拖下去会带来三个问题：

1. 安全与维护窗口变窄：旧大版本逐步退出上游支持，补丁和安全修复不再回灌。
2. 新贡献者的工具链与文档脱节：`docs/03` 写「Spring Boot 不追 4.x」，但上游 4.2 已是稳定线。
3. 后续功能要用的能力（Vite 8、TypeScript 7、Pinia 4、Tauri 2.13）无法在旧版本上验证。

用户在 2026-12-10 明确选择「全面最新（含大版本）」。本 change 负责把四端、CI 与部署镜像一次性对齐到最新稳定版，并用现有测试证明行为不变。

## What Changes

- **服务端**：Spring Boot 3.5.16 → 4.2.0；Spring Framework 7.1 / Security 7.2 / Tomcat 11；Jackson 2 → Jackson 3（`tools.jackson`），Jackson 2 仅保留给 jjwt；JUnit 5 → 6.1；Flyway 11 → 12（改用 `spring-boot-starter-flyway`）；PDFBox 3.0.8、ArchUnit 1.5.1、jjwt 0.13.0；`spring-boot-starter-web` → `spring-boot-starter-webmvc`；测试注解 `@AutoConfigureMockMvc` 改包名。
- **前端**：Node 22 → 26 LTS，pnpm 10 → 12.28.0；Vue 3.5.47、Vite 8.4.2、Vitest 5.1.2、TypeScript 7.0.2（失败则回退 6.0.3）、Pinia 4.1.0、Vue Router 5.6.1、Element Plus 2.14.9、Playwright 1.65.2、Tauri CLI/API 2.13.0、@types/node 26.6.11；重新生成 `pnpm-lock.yaml`。
- **Tauri/Rust**：`cargo update`（tauri 2.12.7 → 2.13.0，另有 88 个兼容 crate）；`rust-version` 提到 1.92；edition 保持 2021。
- **CI**：checkout v7、setup-java v6、setup-node v7、pnpm/action-setup v6、reuse-action v6、gitleaks-action v3、lychee v2.9.0；CI Node 26、pnpm 12.28.0，Java 17 不变。
- **Docker**：mysql 8.4.13、valkey 9.2.2-alpine、seaweedfs 4.57、chroma 1.5.9、nginx 1.29.8-alpine；固定到具体标签。
- **Android 构建工具**：AGP 9.5.3、Kotlin 2.5.0、Gradle 9.9.3，以 Tauri 2.13 模板可支持且 `assembleDebug` 通过为前提。
- **文档**：同步 `docs/03`、`docs/09`、`openspec/config.yaml` 的版本事实；必要时更新 README/CHANGELOG/AGENTS 的测试数与工具链说明。

## Capabilities

无。本次是依赖与工具链升级，不改变任何对外行为、API 契约或数据库结构；`.openspec.yaml` 设置 `skip_specs: true`。README、docs 与 CI 的版本说明属于实现同步，不构成新的系统行为。

## Impact

- 受影响代码与配置：
  - `server/pom.xml` 与 `server/*/pom.xml`
  - `server/**/*.java`（Jackson 3 import、测试自动配置包名）
  - `app/package.json`、`app/pnpm-lock.yaml`、`app/tsconfig.json`（如需）、`app/vite.config.ts`（如需）、`app/vitest.config.ts`（如需）
  - `app/src-tauri/Cargo.toml`、`app/src-tauri/Cargo.lock`
  - `app/src-tauri/gen/android/**`（仅在模板支持时）
  - `.github/workflows/ci.yml`
  - `deploy/docker-compose.yml`
  - `docs/03-技术架构与选型.md`、`docs/09-开源组件选型清单.md`、`openspec/config.yaml`
- 运行时行为：**必须保持不变**。以服务端 199 个测试、前端单测/构建/E2E 为回归门禁。
- 数据库：无新迁移；验证 Flyway 12 在 H2/MySQL 上的既有迁移可重复执行。
- 许可证：只升版本，不引入红线依赖。新增的 Boot 兼容模块与 Gson（仅退路）均为 Apache-2.0；若最终引入 Gson，需在 `docs/09` 登记。
- 发布：不 push、不打 tag；合并与归档由用户决定。
