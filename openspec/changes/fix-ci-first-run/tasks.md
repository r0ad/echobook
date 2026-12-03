# Tasks

- [ ] 1.1 给 `server/mvnw` 与 `scripts/*.sh` 加可执行位（git mode 100755）
- [ ] 1.2 删除 lychee 已不支持的 `--exclude-mail` 参数
- [ ] 1.3 补 SPDX 头：`scripts/check_desktop_bundle.sh`、`server/eb-common/src/main/java/io/r0ad/echobook/common/ErrorCode.java`；`REUSE.toml` 登记 `openspec/**` 为 CC-BY-4.0
- [ ] 1.4 本地验证：`reuse lint`（若已安装）、YAML 解析、`python scripts/check_links.py`、`./mvnw -B verify`
- [ ] 1.5 合并 main 并推送，确认 CI 三个 job 变绿
