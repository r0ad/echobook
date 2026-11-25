# Design — add-desktop-packaging

## 决策

### D1 只做 Windows 产物，macOS 保留配置

Tauri 交叉打包 macOS 需要 macOS 主机与签名证书；Windows 上做不了。本轮验收只覆盖 Windows NSIS/MSI，
macOS 保持 `bundle.targets` 默认并在文档写明「需 macOS，未验证」。

### D2 targets 显式 `["nsis", "msi"]`

不用 `"all"`：`all` 在 Windows 会尝试 `updater` 等不必要目标，且失败信息更杂。显式两个目标便于断言产物。

### D3 关闭 updater 与签名

本轮不发布、不签名；`bundle.createUpdaterArtifacts=false`，不引入证书与更新服务器。
安装包未签名，Windows SmartScreen 会提示「未知发布者」，文档如实说明。

### D4 版本单一来源

`tauri.conf.json` 的 `version` 与 `app/package.json` 的 `version` 都由人工同步；检查脚本读
`package.json` 并与产物文件名比对，防止版本漂移。

### D5 MSI 用 WiX，NSIS 用 Tauri 内置

两者都是 Tauri 官方 target；WiX 首次构建自动下载。若 WiX 下载失败，允许以 NSIS 单目标降级并在
汇报中说明，不静默跳过。

## 风险

- 首次 `tauri build` 会下载 WiX/NSIS，网络受限时失败：重试或退回 NSIS。
- release 构建 Rust 编译较慢（本机 MSVC 长路径/调试信息问题已用 `CARGO_PROFILE_DEV_DEBUG=0` 规避 dev；release 默认无调试信息，风险较低）。
