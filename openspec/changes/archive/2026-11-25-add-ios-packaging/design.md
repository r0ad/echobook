# Design — add-ios-packaging

## D1 · 用 Node 校验 JSON，而不是 jq

仓库已经有 Node 24，`node -e` 读取 `tauri.conf.json` 与 `package.json` 最稳；`jq` 不是 Windows 自带。脚本本身仍是 Bash，便于 macOS 与 Git Bash 共用。

## D2 · 脚本支持 `--root`

真实仓库根与临时负例目录都需要跑同一个校验逻辑。`--root <dir>` 让测试把 `tauri.conf.json`/`package.json`/`icons` 复制到 `mktemp -d` 里改坏再跑，不污染工作区。

校验项与失败信息：

| 字段 | 规则 | 失败信息 |
|---|---|---|
| `identifier` | 必须为 `cn.echobook.app` | `identifier 不是 cn.echobook.app` |
| `productName` | 必须为 `EchoBook` | `productName 不是 EchoBook` |
| `version` | 必须等于 `app/package.json` 的 `version` | `tauri version 与 package.json 不一致` |
| `bundle.iOS.minimumSystemVersion` | 存在且 `major >= 12` | `bundle.iOS.minimumSystemVersion 缺失或低于 12` |
| `bundle.icon` | 每个文件都存在 | `<path> 缺失` |

退出码：0 成功；2 文件缺失；3 字段不满足。统一输出 `FAIL: <原因>` 到 stderr，便于测试断言。

## D3 · 测试用两次执行，不引入 bats

`scripts/tests/ios_config_test.sh`：

1. 正例：`bash scripts/check_ios_config.sh` 必须 exit 0 且输出含 `OK: ios config`。
2. 负例：`tmp=$(mktemp -d)`，复制 `tauri.conf.json`、`package.json`、`icons/`，用 node 删除 `bundle.iOS`，`--root "$tmp"` 必须 exit 3 且输出含 `minimumSystemVersion`。
3. 清理 `tmp`。

不引入 bats/shunit2，避免给贡献者加工具链。

## D4 · 不伪造构建，不写 workflow

iOS 构建需要 macOS runner + Xcode + 签名；在 Windows 上写一个跑不起来的 GitHub Actions 只会制造「看起来能构建」的假象。本轮只交付配置校验与文档；macOS CI 与签名另立 change（需要真实 macOS 验证）。

## D5 · 配置不改，只校验

现有 `tauri.conf.json` 已满足最小契约（`minimumSystemVersion 13.0`、`identifier cn.echobook.app`、`version 0.1.0`）。本轮不改运行配置，避免把「加校验」和「改行为」混在一个 change 里。

## Risks

- `bundle.iOS.developmentTeam` 为空：模拟器可用，真机/上架需填团队 ID；文档说明，不在脚本里强制（避免把开发者个人 ID 写进仓库）。
- 图标是桌面用 PNG/ICO；iOS AppIcon 由 `tauri ios init` 在 macOS 上生成，本轮只校验输入图标存在。
