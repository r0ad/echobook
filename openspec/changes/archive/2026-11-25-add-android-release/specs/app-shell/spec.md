# app-shell — Android release 增量

## ADDED Requirements

### Requirement: release 产物按环境变量签名

系统 SHALL 在四个签名相关环境变量齐全且 keystore 文件存在时，为 Android release 产物签名；缺少任一变量时 SHALL 仍可构建，但产物未签名，并在构建日志中给出明确提示。

#### Scenario: 提供签名材料

- **WHEN** 构建者设置 keystore 路径、别名、store 密码、key 密码后执行 release 构建
- **THEN** 产出的 AAB 通过 `jarsigner -verify` 校验
- **AND** 仓库中不出现 keystore 或密码

#### Scenario: 未提供签名材料

- **WHEN** 构建者未设置签名变量就执行 release 构建
- **THEN** 构建完成但产物未签名
- **AND** 日志明确说明「未签名，不能上架」

### Requirement: 产物校验脚本

系统 SHALL 提供脚本定位 release AAB、断言文件存在且大小合理；带 `--require-signed` 时 SHALL 断言签名有效，签名缺失时以非零退出。

#### Scenario: 校验已签名产物

- **WHEN** 构建者对已签名 AAB 运行 `scripts/check_android_release.sh --require-signed`
- **THEN** 脚本输出 OK 并以 0 退出

#### Scenario: 产物未签名

- **WHEN** 构建者对未签名 AAB 运行同一脚本的 `--require-signed`
- **THEN** 脚本以非零退出并说明未签名
