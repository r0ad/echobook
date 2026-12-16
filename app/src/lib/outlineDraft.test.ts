import { describe, expect, it } from 'vitest'
import type { Outline } from '../api/types'
import {
  createOutlineDraft,
  moveChapter,
  moveStory,
  moveStoryBy,
  storyExcerpt,
  validateDraft,
} from './outlineDraft'

const outline: Outline = {
  bookId: 'b1',
  version: 3,
  createdAt: '2026-12-16T00:00:00Z',
  totalStories: 3,
  gaps: [],
  chapters: [
    { theme: 'childhood', title: '小时候', count: 2, stories: [{ id: 'a' }, { id: 'b' }] },
    { theme: 'career', title: '工作以后', count: 1, stories: [{ id: 'c' }] },
  ],
}

describe('outlineDraft', () => {
  it('copies chapter titles and story ids without sharing mutable arrays', () => {
    const draft = createOutlineDraft(outline)
    expect(draft).toEqual([
      { theme: 'childhood', title: '小时候', storyIds: ['a', 'b'] },
      { theme: 'career', title: '工作以后', storyIds: ['c'] },
    ])
    draft[0].storyIds.push('changed')
    expect(outline.chapters[0].stories.map((story) => story.id)).toEqual(['a', 'b'])
  })

  it('moves chapters up and down and ignores out-of-range moves', () => {
    const draft = createOutlineDraft(outline)
    expect(moveChapter(draft, 1, -1).map((chapter) => chapter.theme)).toEqual(['career', 'childhood'])
    expect(moveChapter(draft, 0, 1).map((chapter) => chapter.theme)).toEqual(['career', 'childhood'])
    expect(moveChapter(draft, 0, -1)).toBe(draft)
    expect(moveChapter(draft, 1, 1)).toBe(draft)
    expect(draft.map((chapter) => chapter.theme)).toEqual(['childhood', 'career'])
  })

  it('moves a story forward and backward inside its chapter', () => {
    const draft = createOutlineDraft(outline)
    const backward = moveStoryBy(draft, 0, 1, -1)
    expect(backward[0].storyIds).toEqual(['b', 'a'])
    expect(backward[1].storyIds).toEqual(['c'])
    expect(draft[0].storyIds).toEqual(['a', 'b'])
    const forward = moveStoryBy(backward, 0, 0, 1)
    expect(forward[0].storyIds).toEqual(['a', 'b'])
    expect(moveStoryBy(draft, 0, 0, -1)).toBe(draft)
    expect(moveStoryBy(draft, 0, 1, 1)).toBe(draft)
    expect(moveStoryBy(draft, 7, 0, 1)).toBe(draft)
  })

  it('moves a story within a chapter to an arbitrary insertion index', () => {
    const draft = [
      { theme: 'childhood', title: '小时候', storyIds: ['a', 'b', 'c'] },
      { theme: 'career', title: '工作以后', storyIds: ['d'] },
    ]
    expect(moveStory(draft, 0, 0, 0, 3)[0].storyIds).toEqual(['b', 'c', 'a'])
    expect(moveStory(draft, 0, 2, 0, 0)[0].storyIds).toEqual(['c', 'a', 'b'])
    expect(moveStory(draft, 0, 1, 0, 99)[0].storyIds).toEqual(['a', 'c', 'b'])
  })

  it('moves a story across chapters at the requested insertion point or appends it', () => {
    const draft = [
      { theme: 'childhood', title: '小时候', storyIds: ['a', 'b'] },
      { theme: 'career', title: '工作以后', storyIds: ['c', 'd'] },
    ]
    const inserted = moveStory(draft, 0, 0, 1, 1)
    expect(inserted[0].storyIds).toEqual(['b'])
    expect(inserted[1].storyIds).toEqual(['c', 'a', 'd'])
    expect(moveStory(inserted, 1, 0, 0, 99).map((chapter) => chapter.storyIds)).toEqual([
      ['b', 'c'],
      ['a', 'd'],
    ])
    expect(draft[0].storyIds).toEqual(['a', 'b'])
    expect(draft[1].storyIds).toEqual(['c', 'd'])
    expect(moveStory(draft, 0, 0, 9, 0)).toBe(draft)
    expect(moveStory(draft, 0, 9, 1, 0)).toBe(draft)
  })

  it('validates blank and overlong titles without mutating the draft', () => {
    const draft = createOutlineDraft(outline)
    expect(validateDraft(draft)).toBeNull()
    expect(validateDraft([{ ...draft[0], title: '   ' }])).toEqual({ index: 0, message: '章节标题不能为空' })
    expect(validateDraft([{ ...draft[0], title: '题'.repeat(61) }])).toEqual({
      index: 0,
      message: '章节标题不能超过 60 个字',
    })
    expect(validateDraft([...draft.slice(0, 1), { ...draft[1], title: '' }])).toEqual({
      index: 1,
      message: '章节标题不能为空',
    })
  })

  it('formats a compact excerpt and handles empty or long content', () => {
    expect(storyExcerpt(' 那年的\n夏天  很热 ', 20)).toBe('那年的 夏天 很热')
    expect(storyExcerpt('一二三四五六七八九十', 6)).toBe('一二三四五…')
    expect(storyExcerpt('一'.repeat(28), 28)).toBe('一'.repeat(28))
    expect(storyExcerpt(' \n\t ', 28)).toBe('（暂无文字摘录）')
  })
})
