# Design

## Context

现有 `PUT /api/v1/books/{id}/outline` 接受有序的 `chapters[{theme,title}]`，服务端重建章节节点并沿用旧章内篇目顺序。目录响应已返回各章 `stories[{id}]`，前端另有 `GET /books/{id}/stories` 可取得讲述原文，无需改动读取结构或数据库。

## API Contract

`PUT /api/v1/books/{bookId}/outline` 请求体扩展为：

```json
{
  "baseVersion": 2,
  "chapters": [
    {"theme": "career", "title": "我的工厂岁月", "storyIds": ["story-b", "story-a"]},
    {"theme": "childhood", "title": "田埂上的童年", "storyIds": []}
  ]
}
```

- `baseVersion` 可选。提供时与最新目录版本比较，不一致返回 `OUTLINE_VERSION_CONFLICT`（`EB-40905`，HTTP 409）。
- `storyIds` 按章可选，但同一次请求要么所有章节都提供列表（可为空数组），要么都不提供。全不提供时保留基础版本各章篇目顺序，兼容旧客户端。
- 提供布局时，把所有 `storyIds` 与基础版本目录中的篇目 ID 集合比对：空值、未知值、重复值、遗漏均返回 `VALIDATION_FAILED`（HTTP 400），且不落盘。
- 服务层所有校验和节点装配在 `outlines.save` 之前完成，复用现有事务保存；新版本节点全部新建 ID，不修改旧版本节点。

## Domain Rules

- `OutlineService.revise(userId, bookId, baseVersion, edits)` 是新增主签名；保留三参数重载转发 `baseVersion=null`。
- `ChapterEdit(theme, title, storyIds)` 记录保留两参数构造器（`storyIds=null`）。
- 人工移动可跨越主题：目标章由提交的篇目归属决定，不按自动关键词重新分类。章节缺口仍按当前版本的章主题计算。
- 允许空章；不允许增删章。未知用户仍 401，非成员仍 404，不泄露书或目录是否存在。
- 自动生成逻辑与读取接口不变；版本冲突校验为应用层乐观检查，仍以数据库版本主键防重复落盘。

## Frontend

- 新增纯函数模块 `app/src/lib/outlineDraft.ts`：`createOutlineDraft`、`moveChapter`、`moveStory`、`moveStoryBy`、`validateDraft`、`storyExcerpt`，不改输入对象，越界操作无副作用。
- `OutlineView.vue` 编辑时渲染每章篇目摘录与操作：HTML5 原生拖拽（拖到篇目上插入其前，拖到章末的放置区追加到章末）、本章上移/下移按钮、目标章下拉（追加到目标章末尾）。保存提交 `{baseVersion, chapters}`；取消丢弃草稿；目录版本冲突时保留草稿、禁用再次保存，并允许用户显式放弃草稿后载入最新版；其他失败也保留草稿并显示服务端消息。
- 讲述摘录通过已有 `api.listStories` 获取并按 ID 匹配；暂无原文或加载失败时显示「（暂无文字摘录）」，不影响目录编辑。拖拽不可用时按钮和下拉完整可达，交互控件提供中文可访问名称。
- 不新增依赖，不引入全局拖拽库。

## Risks

- 两标签页同时保存：过期 `baseVersion` 被拒绝并提示刷新，避免静默覆盖；自动合并留待后续。
- 拖拽事件在触屏和键盘上不稳定：所有能力提供等价的按钮/下拉路径，并分别测试。
- 章节拖拽排序与篇目拖拽共用 HTML5 DnD：章节只提供按钮排序，避免嵌套放置目标冲突。
