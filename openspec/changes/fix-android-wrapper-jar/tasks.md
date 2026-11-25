# Tasks — fix-android-wrapper-jar

- [x] 1.1 `.gitignore` 反忽略 gradle-wrapper.jar；删除并重新 `tauri android init` 拿回 jar
- [x] 1.2 干净状态构建 debug APK，`scripts/check_android_apk.sh` 通过
- [ ] 2.1 全量验证（links/compose/openspec validate）→ `--no-ff` 合并 main → 勾选提交
