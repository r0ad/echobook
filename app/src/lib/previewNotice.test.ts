import { describe, expect, it } from 'vitest'
import { previewUnoutlinedNotice } from './previewNotice'

describe('previewUnoutlinedNotice', () => {
  it('explains that unoutlined stories were appended as a temporary chapter', () => {
    const notice = previewUnoutlinedNotice(2)

    expect(notice).toContain('2 篇讲述尚未编入目录')
    expect(notice).toContain('最后一章「尚未编入目录」')
    expect(notice).toContain('目录页整理')
  })

  it('shows nothing when every story is already in the outline', () => {
    expect(previewUnoutlinedNotice(0)).toBe('')
    expect(previewUnoutlinedNotice(-1)).toBe('')
  })
})
