# Design — fix-android-wrapper-jar

## 根因

根 `.gitignore` 有全局 `*.jar`（为了排除构建产物），`gen/android/gradle/wrapper/gradle-wrapper.jar` 因此没有被 `git add`。
合并后的 main 里只有 `gradle-wrapper.properties`，`gradlew.bat` 调用时找不到 jar。

## 修法

- 在 `.gitignore` 紧邻 `*.jar` 之后加反忽略：`!app/src-tauri/gen/android/gradle/wrapper/gradle-wrapper.jar`。
- 重新生成一次工程（删除 `gen/android` 后 `pnpm tauri android init --ci`）以拿回 wrapper jar；
  生成结果与已提交版本对比，只应多出 jar 与必要的换行差异。
- 构建并跑 `scripts/check_android_apk.sh` 作为验收。

## 备选

- 运行时用 `gradle` 系统命令替代 wrapper：不选，团队机器不一定装了匹配版本。
- 每次构建前 `tauri android init`：不选，会覆盖手工配置且违背 D1。

## 风险

- 仓库多一个约 60KB 的二进制 jar：可接受，Gradle wrapper 的标准做法。
