# Proposal — fix-android-wrapper-jar

## Why

`add-mobile-packaging` 合并后，干净检出无法直接构建 Android：`gen/android/gradle/wrapper/gradle-wrapper.jar`
被根 `.gitignore` 的 `*.jar` 规则排除，没有进仓库。构建时报
`Unable to access jarfile .../gradle-wrapper.jar`，只能重新 `tauri android init` 才能恢复。
这违反了「提交 gen/android 让新克隆直接可构建」的设计决策（D1）。

## What Changes

1. 在 `.gitignore` 中对 `app/src-tauri/gen/android/gradle/wrapper/gradle-wrapper.jar` 做显式反忽略。
2. 把 `gradle-wrapper.jar` 纳入版本控制（连同 `gradlew`/`gradlew.bat`）。
3. 在干净状态下重跑 debug APK 构建与 `scripts/check_android_apk.sh`，确认不再依赖 init。

## Impact

- 修改：`.gitignore`、`app/src-tauri/gen/android/gradle/wrapper/gradle-wrapper.jar`（新增）。
- 不改业务代码、不改规格行为；`app-shell` 的移动端能力不变。
