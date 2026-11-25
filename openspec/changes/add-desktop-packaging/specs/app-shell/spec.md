# app-shell 规格增量 — 桌面安装包

## ADDED Requirements

### Requirement: Windows 桌面安装包可构建

系统 SHALL 在 Windows 上通过 `pnpm tauri build` 产出可安装的桌面产物，且不依赖开发服务器。

#### Scenario: 构建 NSIS 与 MSI

- **WHEN** 在仓库的 `app/` 下执行 `pnpm tauri build`
- **THEN** `src-tauri/target/release/bundle/` 下出现 NSIS `.exe` 与 `.msi` 安装包
- **AND** 两个产物的版本与 `app/package.json` 的 `version` 一致

#### Scenario: 打包后前端来自 dist

- **WHEN** 安装并启动打包产物
- **THEN** 应用加载内置前端资源，不请求 `localhost:5173` 开发服务器

### Requirement: 安装包元数据可核对

系统 SHALL 在安装包与可执行文件中写入统一的名称、标识与发布者。

#### Scenario: 产物元数据

- **WHEN** 检查安装包文件名或可执行文件版本信息
- **THEN** 产品名为 `EchoBook`、标识为 `cn.echobook.app`、版本为 `0.1.0`
- **AND** 发布者为 `EchoBook`
