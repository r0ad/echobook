import type { Outline } from '../api/types'

export interface OutlineDraftChapter {
  theme: string
  title: string
  storyIds: string[]
}

export const TITLE_MAX_LENGTH = 60

export function createOutlineDraft(outline: Pick<Outline, 'chapters'>): OutlineDraftChapter[] {
  return outline.chapters.map((chapter) => ({
    theme: chapter.theme,
    title: chapter.title,
    storyIds: chapter.stories.map((story) => story.id),
  }))
}

export function moveChapter(
  chapters: OutlineDraftChapter[],
  index: number,
  delta: number,
): OutlineDraftChapter[] {
  const target = index + delta
  if (index < 0 || index >= chapters.length || target < 0 || target >= chapters.length || delta === 0) {
    return chapters
  }
  const copy = [...chapters]
  const [item] = copy.splice(index, 1)
  copy.splice(target, 0, item)
  return copy
}

/**
 * 把一篇讲述插入目标章的最终位置。insertIndex 是拿出该篇之后、目标章内的下标；
 * 越界时夹到章节尾部。来源或目标无效时返回原数组，供界面判断是否为无操作。
 */
export function moveStory(
  chapters: OutlineDraftChapter[],
  fromChapter: number,
  fromIndex: number,
  toChapter: number,
  insertIndex: number,
): OutlineDraftChapter[] {
  const source = chapters[fromChapter]
  const target = chapters[toChapter]
  if (!source || !target || fromIndex < 0 || fromIndex >= source.storyIds.length) return chapters

  if (fromChapter === toChapter) {
    const storyIds = [...source.storyIds]
    const position = Math.max(0, Math.min(insertIndex, storyIds.length - 1))
    if (position === fromIndex) return chapters
    const [storyId] = storyIds.splice(fromIndex, 1)
    storyIds.splice(position, 0, storyId)
    const copy = [...chapters]
    copy[fromChapter] = { ...source, storyIds }
    return copy
  }

  const sourceIds = [...source.storyIds]
  const [storyId] = sourceIds.splice(fromIndex, 1)
  const targetIds = [...target.storyIds]
  targetIds.splice(Math.max(0, Math.min(insertIndex, targetIds.length)), 0, storyId)
  const copy = [...chapters]
  copy[fromChapter] = { ...source, storyIds: sourceIds }
  copy[toChapter] = { ...target, storyIds: targetIds }
  return copy
}

export function moveStoryBy(
  chapters: OutlineDraftChapter[],
  chapterIndex: number,
  storyIndex: number,
  delta: number,
): OutlineDraftChapter[] {
  const source = chapters[chapterIndex]
  if (!source || storyIndex < 0 || storyIndex >= source.storyIds.length) return chapters
  const target = storyIndex + delta
  if (target < 0 || target >= source.storyIds.length || delta === 0) return chapters
  return moveStory(chapters, chapterIndex, storyIndex, chapterIndex, target)
}

export interface DraftTitleError {
  index: number
  message: string
}

export function validateDraft(chapters: OutlineDraftChapter[]): DraftTitleError | null {
  for (const [index, chapter] of chapters.entries()) {
    const title = chapter.title.trim()
    if (!title) return { index, message: '章节标题不能为空' }
    if (title.length > TITLE_MAX_LENGTH) {
      return { index, message: `章节标题不能超过 ${TITLE_MAX_LENGTH} 个字` }
    }
  }
  return null
}

export function storyExcerpt(content: string, maxLength = 28): string {
  const compact = content.replace(/\s+/g, ' ').trim()
  if (!compact) return '（暂无文字摘录）'
  if (compact.length <= maxLength) return compact
  return `${compact.slice(0, Math.max(0, maxLength - 1)).trimEnd()}…`
}
