## Why

用户明确指出「app 页面样式太丑陋了简单了」。当前 `app/` 只有零散的页面级样式：颜色、间距、圆角各自为政，组件基本是 Element Plus 默认外观，页面之间没有统一的视觉语言；窄屏只是把桌面布局挤小。功能已经跑通，但产品看起来像内部原型，不像一本关于家人的书。

## What Changes

- 建立一套全局设计令牌（色板、字体层级、间距、圆角、阴影、动效），并把 Element Plus 主题变量映射到这套令牌。
- 统一应用外壳：品牌顶栏、内容最大宽度、页头（eyebrow/标题/说明/操作区）、卡片、空态、按钮组。
- 重做 8 个页面：登录、书架、讲述、会话、记忆、成稿、目录、预览；桌面（≥1024px）与移动（390px）都要可用、好看。
- 增加 Playwright 视觉回归：8 个桌面页面 + 4 个移动页面截图基线，禁用动画后二次运行稳定通过。
- 保持现有接口、路由与业务流程不变；不新增运行时依赖。

## Impact

- Affected specs: `app-shell`
- Affected code: `app/src/styles.css`、`app/src/styles/tokens.css`（新增）、`app/src/App.vue`、`app/src/views/*.vue`、`app/src/components/`（新增共享组件）、`app/e2e/**`
- 后端、数据库、API 契约不变。
- 文档：`app/README.md`、根 `README.md`、`ROADMAP.md` 需同步视觉与视觉回归说明。
