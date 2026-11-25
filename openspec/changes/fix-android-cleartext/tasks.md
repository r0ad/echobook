# Tasks — fix-android-cleartext

- [ ] 1.1 新增 `app/src-tauri/gen/android/app/src/debug/AndroidManifest.xml` 与 `res/xml/network_security_config.xml`（cleartext 仅 debug）
- [ ] 1.2 `VITE_API_BASE_URL=http://10.0.2.2:18080` 重建 debug APK，`adb install -r`，截图确认书架加载种子书
- [ ] 1.3 `app/README.md` 补「debug 明文 / release 不放开」说明；跑 links、compose、openspec validate
- [ ] 1.4 合并 main、删 worktree、勾选并提交；归档
