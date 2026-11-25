# Spec Delta — app-shell (iOS packaging)

## ADDED Requirements

### Requirement: iOS 构建配置可被确定性校验

仓库 SHALL 提供一个脚本，校验 iOS 构建所需的最小配置：应用标识符、产品名、版本号与 `app/package.json` 一致，`bundle.iOS.minimumSystemVersion` 存在且不低于 12，桌面图标文件存在。校验失败时 SHALL 以非 0 退出并指出缺失或冲突的字段。

#### Scenario: 配置正确

- **WHEN** 在仓库根执行 `bash scripts/check_ios_config.sh`
- **THEN** 输出 `OK: ios config` 并以 0 退出

#### Scenario: 缺少 iOS 配置

- **WHEN** 用 `--root` 指向一份删除了 `bundle.iOS` 的临时副本执行脚本
- **THEN** 以非 0 退出，输出指出 `bundle.iOS.minimumSystemVersion` 缺失

### Requirement: iOS 文档如实说明平台边界

`app/README.md` SHALL 写清 iOS 只能在 macOS + Xcode 上构建、`developmentTeam` 如何填写、模拟器与真机的后端地址差异；MUST NOT 宣称在 Windows 上已完成 iOS 构建或签名。

#### Scenario: 读者按文档操作

- **WHEN** 读者在 Windows 上查看 iOS 章节
- **THEN** 文档明确写着需要 macOS，并给出 `pnpm tauri ios init` / `pnpm tauri ios build` 的步骤
- **AND** 文档标注「本机未验证 iOS 构建」
