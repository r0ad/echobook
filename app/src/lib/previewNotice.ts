/** 未编排讲述被临时附加到预览末尾时的说明；全部已编排时不显示。 */
export function previewUnoutlinedNotice(unoutlinedStories: number): string {
  if (!Number.isFinite(unoutlinedStories) || unoutlinedStories <= 0) return ''
  return `本次预览有 ${unoutlinedStories} 篇讲述尚未编入目录，已暂放在最后一章「尚未编入目录」。请到目录页整理后再生成正式版本。`
}
