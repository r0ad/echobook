# app-shell 规格增量 — 移动端打包

## ADDED Requirements

### Requirement: Android debug APK 可构建

系统 SHALL 能通过仓库内脚本构建出 Android debug APK，并且构建产物是可检查的（不是只在文档里声明支持）。

#### Scenario: 本机构建成功

- **WHEN** 开发者在本机执行 Android debug 构建
- **THEN** 生成 APK 文件，退出码为 0
- **AND** APK 的包名为 `cn.echobook.app`、版本号来自 `app/package.json`

#### Scenario: 构建产物可被脚本判定

- **WHEN** 执行 `scripts/check_android_apk.sh`
- **THEN** 脚本用 `aapt2 dump badging` 读取 APK，断言包名、版本号与 minSdk 符合预期
- **AND** 脚本失败时以非 0 退出并打印缺失项

### Requirement: 移动端 API 基址可在构建时注入

系统 SHALL 允许在构建移动端时指定后端地址，且默认不把 `127.0.0.1` 硬编码进 APK。

#### Scenario: 模拟器指向宿主机

- **WHEN** 以 `VITE_API_BASE_URL=http://10.0.2.2:18080` 构建 Android 包
- **THEN** 应用内所有 API 请求走该地址

#### Scenario: 真机指向局域网

- **WHEN** 以 `VITE_API_BASE_URL=http://192.168.x.x:18080` 构建并安装到同一局域网真机
- **THEN** 应用能读到后端返回的书架数据（后端需监听非回环地址）

### Requirement: 调试构建允许明文 HTTP，正式构建不允许

系统 SHALL 只在 debug 构建中放开 cleartext HTTP，release 构建保持 Android 默认的 HTTPS 限制。

#### Scenario: debug 可连本地后端

- **WHEN** 安装 debug APK 并访问 `http://10.0.2.2:18080`
- **THEN** 请求成功，不被 `NetworkSecurityPolicy` 拦截

#### Scenario: release 不放开明文

- **WHEN** 检查 release 的合并清单/网络安全配置
- **THEN** 不包含全局 `usesCleartextTraffic=true`

### Requirement: iOS 工程配置与构建边界明确

系统 SHALL 提供 iOS 侧配置与可执行的构建步骤说明；在无法构建的平台上不得宣称构建通过。

#### Scenario: Windows 上如实说明

- **WHEN** 开发者在 Windows 上查看 `app/README.md` 的 iOS 部分
- **THEN** 明确写出需要 macOS + Xcode，并给出 `pnpm tauri ios init` / `pnpm tauri ios build` 的步骤
- **AND** 仓库状态与汇报中不出现「iOS 构建通过」
