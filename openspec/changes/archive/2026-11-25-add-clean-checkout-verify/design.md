# Design — 干净检出验证

## D1. 用 `git worktree add --detach HEAD`，不用 `git clone`

clone 会带上 `.git` 历史、远端与工作区配置，且慢；`git archive` 在本机 Windows 上对中文文件名解包报 `Invalid empty pathname`（bsdtar 编码问题），实测不可靠。`git worktree add --detach HEAD` 只检出**已提交**文件、不带未提交修改，满足「干净检出」语义，且跨平台稳定。如果 wrapper jar 没提交，检出物里就没有，脚本在下游构建前就会失败。

## D2. 隔离 Cargo target 与 pnpm store

- `CARGO_TARGET_DIR` 指向临时目录，避免污染仓库 `app/src-tauri/target`，也避开 Windows 长路径。
- `CARGO_PROFILE_DEV_DEBUG=0`：本机 MSVC `vswhom-sys` 在默认 debuginfo 下报 `D8050`，关闭调试信息是已知绕过。
- pnpm 复用全局 store（`--prefer-offline`），不重复下载。

## D3. 缺环境就明确失败

依次检查 `ANDROID_HOME`、`NDK_HOME`、`rustup target list --installed` 含 `aarch64-linux-android`。缺任何一项：打印 `SKIP:` 或 `FAIL:` 并以 2 退出，绝不假通过。

## D4. 验收复用现有脚本

构建完调用 `scripts/check_android_apk.sh`（aapt2 断言包名/版本/minSdk），不重写断言。APK 路径用 `find` 取 `universal/debug` 下产物，避免硬编码 flavor。

## D5. `--print-plan` 是契约也是测试点

计划输出固定四步字符串，测试断言它们存在；这样文档、测试、脚本共用同一份「步骤真相」，不会三处漂移。

## 风险

- 首次构建需要 Gradle/WiX 之外的依赖下载，网络差会超时；脚本保留日志路径（`--keep`）。
- 脚本耗时数分钟，不纳入默认门禁，只在发布/大改前手动跑。
