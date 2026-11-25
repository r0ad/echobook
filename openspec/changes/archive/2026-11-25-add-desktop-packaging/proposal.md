# Proposal — add-desktop-packaging

## Why

`add-app-shell` 交付了可在 `cargo check` 下通过的 Tauri 桌面壳，但 `bundle.active=false`：
用户拿不到可安装的 Windows 产物，也无法验证「打包后的前端（dist）在没有 dev server 时能跑」。
第一阶段目标是「桌面 + Web 跑通」，桌面只有源码不算跑通，必须有可安装包。

## What Changes

1. 打开 Tauri bundling：Windows 产出 NSIS 安装包与 MSI，macOS 保留配置（本轮不在 Windows 上验证）。
2. 补齐安装包元数据：productName、identifier、version、publisher、category、short/long description。
3. 新增 `scripts/check_desktop_bundle.sh`：断言安装包存在、尺寸合理、版本与 `app/package.json` 一致。
4. 文档补齐 Windows 打包与安装步骤、产物路径；iOS/macOS 仍标「未验证」。

## Impact

- 修改：`app/src-tauri/tauri.conf.json`、`app/README.md`、`README.md`、`ROADMAP.md`、`AGENTS.md`（状态计数）、新增脚本。
- 不改业务代码与后端；Playwright E2E 仍走 dev server，不受影响。
- 首次构建会由 Tauri 下载 NSIS/WiX 工具链（网络依赖）。
