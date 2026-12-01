## Context

`app/` 已有 8 个业务页面与完整接口，但样式散落在各视图与 `styles.css`，主要依赖 Element Plus 默认值；窄屏仅做了最小适配。功能测试 7 条已覆盖主链，重做界面必须保证这些用例继续通过，并补上视觉回归。

## Goals / Non-Goals

**Goals**

- 用一套令牌统一颜色、字号、间距、圆角、阴影。
- 统一外壳与页面骨架，让 8 个页面看起来是同一本书。
- 桌面与 390px 都可用，视觉回归可重复。
- 不引入运行时依赖，离线可用。

**Non-Goals**

- 不新增业务功能，不改接口、数据库、后端。
- 不引入 Tailwind/UnoCSS/UI 框架，不引入图标库。
- 不做主题切换、暗色模式（留待后续）。

## Decisions

### D1 · 令牌放 CSS 变量，Element Plus 映射到同一组变量

新增 `app/src/styles/tokens.css`，定义 `--eb-*` 令牌；在 `:root` 上把 Element Plus 的 `--el-color-primary`、`--el-border-radius-base`、`--el-font-family` 等映射过去。理由：Element Plus 组件自带大量样式，逐个覆盖成本高；映射变量能一次统一按钮、输入框、标签、对话框。错误代价：某些组件内部写死颜色，需要局部兜底。

### D2 · 暖纸墨色，衬线标题 + 无衬线正文

色板：纸色 `#F6F1E7`、卡片 `#FFFDF8`、墨色 `#2A2622`、次级文字 `#6E655A`、主色陶土 `#A24E2E`、辅助鼠尾草 `#5F7159`、边框 `#E3D9C8`。标题用系统衬线栈（Songti SC / SimSun / Noto Serif CJK），正文用系统无衬线栈（PingFang SC / Microsoft YaHei / system-ui）。理由：回忆录产品需要“纸与印”的气质，同时避免外部字体请求。错误代价：Windows 与 macOS 字形略有差异，视觉基线按当前 CI 环境固定。

### D3 · 共享组件只用 Vue 单文件组件 + 语义类名

新增 `AppShell`（顶栏/内容容器）、`PageHeader`、`EmptyState`、`SectionCard`、`Stat` 等小组件；不引入组件库。理由：页面结构简单，自建 5 个小件比引库更可控；同时保证视觉一致。错误代价：后续若页面复杂化，可能需要再抽。

### D4 · 移动端保留 Vant Tabbar，页面内容单列

≤768px 隐藏桌面导航、显示 Vant Tabbar；卡片单列、主按钮全宽、触控目标 ≥44px。理由：已有移动用例与 Tabbar 行为，不推倒重来。错误代价：Vant 与 Element Plus 两套组件的圆角/间距需要令牌拉平。

### D5 · 视觉回归用 Playwright 截图，基线随仓库提交

新增 `e2e/desktop/visual.spec.ts` 与 `e2e/mobile/visual.spec.ts`；在测试内通过 API 创建固定标题、固定正文的书与讲述，再逐页截图；`animations:'disabled'`、`caret:'hide'`、`maxDiffPixelRatio: 0.02`。桌面 8 页、移动 4 页。理由：截图是最直接的美术回归；固定数据避免列表顺序抖动。错误代价：不同机器字体渲染差异会导致基线漂移，需要固定 CI 镜像或调高阈值。

### D6 · 页面不显示动态时间戳

为避免截图抖动，页面标题区不显示“创建于 x 分钟前”；需要时间信息时放在详情或 tooltip。理由：相对时间每秒变化，视觉基线无法稳定。错误代价：信息密度略降。

## Risks / Trade-offs

- 视觉基线在不同操作系统渲染不同 → 基线在 Windows 本机生成并提交，CI 若跑 Linux 需加字体或跳过视觉项目。
- Element Plus 内部样式覆盖不全 → 用 `:where` 低优先级变量映射 + 少量局部覆盖。
- 页面重写可能碰坏既有选择器 → 保留 `.auth-submit`、`.mobile-tabbar`、`.server-btn`、`.connection-bar` 等测试依赖的类名。

## Migration Plan

1. 先落令牌与外壳，页面逐个替换；每页替换后跑现有 e2e。
2. 全部页面完成后补视觉用例，生成基线并提交。
3. 更新 `app/README.md` 的页面与视觉说明。
4. 回滚策略：本次仅前端样式与模板，`git revert` 合并提交即可，无数据迁移。

## Open Questions

- 视觉基线是否纳入 CI？当前 CI 在 Ubuntu，字体不同，先只在本地/Windows 跑视觉项目，CI 暂不阻断。
