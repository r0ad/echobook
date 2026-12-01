# Polish navigation tabs

## Why

用户反馈「app 的 tab 太难看了」：顶部导航活动项是一整块深色药丸，移动端底部 tabbar 仍是 Vant 默认蓝色文字，和暖纸墨色的设计系统冲突。

## What Changes

- 顶部导航改为编辑式下划线：活动项用主色短下划线 + 加粗，不再用深色整块底。
- 移动端 tabbar 用设计令牌覆盖 Vant 变量：纸色背景、墨色文字、主色活动项、活动项短下划线。
- 更新 12 张视觉基线并保持通过。

## Non-goals

- 不改路由、不改导航结构、不新增图标或依赖。
- 不改登录页的登录/注册切换。

## Impact

- app 仅样式：`app/src/styles.css`
- 视觉基线：`app/e2e/visual/visual.spec.ts-snapshots/`
