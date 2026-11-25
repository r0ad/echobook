# Design — add-mobile-layout

## 决策

### D1 用 Vant Tabbar，仅做移动导航

- 引入 `vant` 4（MIT），只使用 `Tabbar`/`TabbarItem`，用 `route` 模式绑定现有路由。
- 安装方式：`app.use(Vant)` 全量注册，先换取最简单的接入；后续若包体成为问题，再换 `unplugin-vue-components` 按需。**理由**：当前前端包体已 1MB 量级，Vant 全量样式增量可接受，按需插件需要额外构建复杂度。

### D2 显示/隐藏交给 CSS，不做 JS 断点分支

- 顶部 `.nav` 在 `max-width: 768px` 下 `display:none`；底部 `.mobile-tabbar` 默认 `display:none`，窄屏才 `display:block`。
- **理由**：避免 JS 监听 resize 引起路由切换时闪烁；Playwright 两个 viewport 各取所需，桌面 E2E 不受影响。

### D3 移动 E2E 独立 project

- `playwright.config.ts` 增加 `mobile` project：`devices['Pixel 5']` 基底 + `viewport {width:390,height:844}`、`channel: 'msedge'`、`isMobile: true`、`hasTouch: true`。
- 新增 `e2e/mobile-shell.spec.ts`：建书 → 讲述 → 目录，断言 `.mobile-tabbar` 可见、`.nav` 隐藏。
- **理由**：不把 viewport 塞进同一 project，避免桌面用例被移动 UA 影响；webServer 复用同一份配置。

### D4 移动适配只改通用容器

- `styles.css` 增加 `@media (max-width: 768px)`：`.shell` 左右 14px、`.topbar` 紧凑、`.row` 的按钮全宽、`.card` 内边距 14px、页面底部留出 `60px + env(safe-area-inset-bottom)`。
- 不改页面结构与 Element Plus 组件；桌面视觉不动。

### D5 不引入 Vant 表单

- 讲述输入仍是 Element Plus `el-input`/`el-button`。**理由**：两套表单混用会造成校验与交互不一致；移动端优先解决导航与布局。

## 风险

- Vant 全量样式可能与 Element Plus 的 CSS 变量冲突 → 只在移动断点内使用 Vant 组件，桌面路径不渲染 tabbar。
- `env(safe-area-inset-bottom)` 在 Web/桌面为 0，不影响桌面。
- Playwright mobile project 使用 msedge 的移动仿真，不等于真机；真机仍需人工验收。
