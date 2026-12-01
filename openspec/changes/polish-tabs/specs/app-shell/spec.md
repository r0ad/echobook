# delta for app-shell

## ADDED Requirements

### Requirement: 顶部导航活动态使用主色下划线

系统 SHALL 用主色短下划线与加粗表示当前导航项，不使用深色整块背景。

#### Scenario: 活动项与非活动项可区分

- **WHEN** 用户在书架或任一子页面
- **THEN** 对应导航项文字变深、加粗并出现主色下划线
- **AND** 其余导航项保持墨色正文与透明背景

#### Scenario: 键盘焦点可见

- **WHEN** 用户用 Tab 键聚焦导航链接
- **THEN** 链接显示 2px 主色焦点轮廓

### Requirement: 移动端 tabbar 使用设计令牌

系统 SHALL 让移动端底部 tabbar 的背景、文字与活动色来自设计令牌，不使用 Vant 默认蓝色。

#### Scenario: 窄屏活动项

- **WHEN** 视口宽度 ≤768px 且用户在某页
- **THEN** tabbar 背景为纸色、文字为墨色、活动项为主色且加粗并有 2px 短线


### Requirement: 底部 tab 选中项与当前页面一致

系统 SHALL 让底部 tabbar 的选中项反映当前页面；无书上下文时只有「书架」选中。

#### Scenario: 书架页

- **WHEN** 用户在书架页且尚未进入任何书
- **THEN** 底部只有「书架」为活动态
- **AND** 点击其他 tab 不会把选中态错配到别的项
