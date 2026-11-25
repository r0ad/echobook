# Tasks — add-desktop-packaging

- [x] 1.1 `tauri.conf.json` 打开 bundle（nsis+msi）、补元数据；新增 `scripts/check_desktop_bundle.sh`
- [x] 1.2 Windows `pnpm tauri build` 产出 NSIS+MSI，脚本断言版本与尺寸通过
- [ ] 2.1 更新 app/README、README、ROADMAP、AGENTS 状态与安装步骤
- [ ] 2.2 全量验证（pnpm test/build、mvnw verify、links、compose、openspec validate）
- [ ] 2.3 `--no-ff` 合并 main、删 worktree、签出 main、勾选提交
