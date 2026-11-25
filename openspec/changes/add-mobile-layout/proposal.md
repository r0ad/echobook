# Change: add-mobile-layout

## Why

桌面/Web 已跑通，Android debug APK 也能安装；但界面仍是桌面布局：顶部横向导航在 390px 宽屏上换行、操作按钮与卡片拥挤，移动端没有底部导航。装到手机上「能用」但不好用，验收也没覆盖窄屏。

## What Changes

- 窄屏（≤768px）显示 Vant `Tabbar` 底部导航：书架、讲述、会话、记忆、目录；桌面继续用顶部导航。
- 移动端间距、卡片、按钮做基础适配（全宽按钮、底部安全区、触控尺寸），不改桌面视觉。
- Playwright 增加 `mobile` project（390×844、触屏），用一条用例走「建书 → 讲述 → 目录」，并断言底部导航可见、桌面导航隐藏。
- 不改变后端、不改变路由结构、不替换桌面 Element Plus。

## Impact

- Affected specs: `app-shell`（新增移动端导航与窄屏验收场景）
- Affected code: `app/src/App.vue`、`app/src/main.ts`、`app/src/styles.css`、`app/playwright.config.ts`、`app/e2e/`、`app/package.json`（新增 `vant`，MIT）
- Affected docs: `app/README.md`、`README.md`、`ROADMAP.md`、`AGENTS.md`（状态与命令）
