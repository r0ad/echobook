# Proposal — add-ios-packaging

## Why

桌面/Web 与 Android 已有可验证产物，但 iOS 一直是「配置就绪、未验证」的口头承诺：Windows 上无法运行 Xcode，`tauri.conf.json` 里的 iOS 配置也没有任何自动校验。等到 macOS 上才发现 identifier、版本号或最低系统版本不对，返工成本高。本轮把 iOS 的**配置契约**固定下来，并给出可执行的 macOS 操作手册与边界声明。

## What Changes

- 新增 `scripts/check_ios_config.sh`：校验 `app/src-tauri/tauri.conf.json` 的 `identifier`、`productName`、`version`（与 `app/package.json` 一致）、`bundle.iOS.minimumSystemVersion`、桌面图标文件存在；支持 `--root` 便于用临时坏配置做负例测试。
- 新增 `scripts/tests/ios_config_test.sh`：正例（仓库根）通过、负例（删掉 `bundle.iOS` 的临时副本）必须失败。
- 新增 `app/.env.ios.example`：模拟器 `127.0.0.1`、真机局域网 IP 两种取值。
- 重写 `app/README.md` 的 iOS 节：macOS + Xcode 步骤、`developmentTeam` 填法、模拟器与真机差异、Windows 不可构建的明确声明。
- 同步根 `README.md`、`ROADMAP.md`、`AGENTS.md` 的状态口径（iOS 配置可校验、构建仍未验证）。

## Impact

- 代码：仅新增两个 shell 脚本与一个 env 示例；不改 Tauri 配置本身（现有配置已满足契约）。
- 规格：`app-shell` capability 增量（iOS 配置与边界）。
- 测试：shell 测试可在 Windows（Git Bash）与 macOS 运行，不依赖 Xcode。
- 不涉及：iOS 签名、App Store 上架、macOS 公证（仍需 macOS 与证书，另立 change）。

## Non-goals

- 不在 Windows 上伪造 iOS 构建通过。
- 不提交任何证书、描述文件或团队 ID。
- 不引入新的 npm/cargo 依赖。
