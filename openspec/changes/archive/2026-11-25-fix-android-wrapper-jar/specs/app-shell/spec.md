# app-shell 规格增量 — Android 干净构建

## ADDED Requirements

### Requirement: 干净检出后可直接构建 Android

系统 SHALL 在未执行过 `tauri android init` 的干净检出上直接完成 Android debug 构建。

#### Scenario: 新克隆直接构建

- **WHEN** 新克隆仓库并安装依赖后执行 Android debug 构建
- **THEN** 构建成功产出 APK，不需要先运行 `pnpm tauri android init`
- **AND** `scripts/check_android_apk.sh` 对产物断言通过
