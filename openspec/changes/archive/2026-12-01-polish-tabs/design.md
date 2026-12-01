# Design

## D1 顶部导航只用 CSS

`.nav a` 去掉 `border-radius` 与深色背景，改为相对定位；`.router-link-active::after` 画 16px 宽、2px 高的主色短线。焦点态用 `:focus-visible` 轮廓，不动 DOM。

## D2 Vant tabbar 用 CSS 变量覆盖

在主色加载顺序上 `styles.css` 位于 `vant/lib/index.css` 之后，直接覆盖：

```css
.mobile-tabbar {
  --van-tabbar-background: var(--eb-surface);
  --van-tabbar-item-text-color: var(--eb-muted);
  --van-tabbar-item-active-color: var(--eb-primary);
  --van-tabbar-height: 56px;
}
```

活动项文本加粗，并加 2px 主色短线；不引入图标。

## D3 基线一次性更新

视觉基线与导航强相关（8 桌面 + 4 移动）；`--update-snapshots` 后必须再跑一遍确认稳定。登录页无导航，预期不变。
