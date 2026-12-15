import { describe, expect, it } from 'vitest'
import type { Draft, FinalStatus } from '../api/types'
import {
  finalSourceSummary,
  isDraftSelected,
  needsPendingAcknowledgement,
  toRevisePayload,
} from './finalSelection'

function finalStatus(overrides: Partial<FinalStatus> = {}): FinalStatus {
  return {
    storyId: 's1',
    confirmed: false,
    source: null,
    draftId: null,
    draftVersion: null,
    revision: 0,
    confirmedBy: null,
    confirmedAt: null,
    ...overrides,
  }
}

function draft(overrides: Partial<Draft> = {}): Draft {
  return {
    id: 'd1',
    storyId: 's1',
    version: 2,
    title: '标题',
    status: 'DRAFT',
    generatedBy: 'STUB',
    createdAt: '2026-12-15T10:00:00Z',
    paragraphs: [
      {
        orderNo: 1,
        text: '正文',
        sourceQuote: '原话',
        needsConfirmation: false,
      },
    ],
    ...overrides,
  }
}

describe('finalSourceSummary', () => {
  it('returns zero counts for an empty book', () => {
    expect(finalSourceSummary([])).toEqual({
      confirmedDrafts: 0,
      confirmedOriginals: 0,
      pendingOriginal: 0,
      unavailableDrafts: 0,
    })
  })

  it('counts confirmed drafts, confirmed originals, pending originals and unavailable drafts', () => {
    const finals: FinalStatus[] = [
      finalStatus({
        storyId: 's1',
        confirmed: true,
        source: 'DRAFT',
        draftId: 'd1',
        draftVersion: 2,
        revision: 2,
      }),
      finalStatus({ storyId: 's2', confirmed: true, source: 'ORIGINAL', revision: 1 }),
      finalStatus({ storyId: 's3', confirmed: false, source: null, revision: 0 }),
      finalStatus({ storyId: 's4', confirmed: false, source: 'ORIGINAL', revision: 0 }),
      finalStatus({ storyId: 's5', confirmed: false, source: 'DRAFT', revision: 3 }),
    ]

    expect(finalSourceSummary(finals)).toEqual({
      confirmedDrafts: 1,
      confirmedOriginals: 1,
      pendingOriginal: 2,
      unavailableDrafts: 1,
    })
  })

  it('does not treat a legacy null source as a confirmed draft', () => {
    const summary = finalSourceSummary([
      finalStatus({ storyId: 's1', confirmed: false, source: null }),
      finalStatus({ storyId: 's2', confirmed: true, source: null }),
    ])
    expect(summary.confirmedDrafts).toBe(0)
    expect(summary.pendingOriginal).toBe(1)
  })
})

describe('isDraftSelected', () => {
  it('is true only for the confirmed draft with the same id', () => {
    const confirmed = finalStatus({
      confirmed: true,
      source: 'DRAFT',
      draftId: 'd2',
      draftVersion: 2,
      revision: 1,
    })
    expect(isDraftSelected(confirmed, 'd2')).toBe(true)
    expect(isDraftSelected(confirmed, 'd1')).toBe(false)
    expect(isDraftSelected(confirmed, null)).toBe(false)
    expect(isDraftSelected(null, 'd2')).toBe(false)
  })

  it('is false when original is confirmed or the draft reference is unavailable', () => {
    expect(
      isDraftSelected(finalStatus({ confirmed: true, source: 'ORIGINAL', revision: 1 }), 'd2'),
    ).toBe(false)
    expect(
      isDraftSelected(
        finalStatus({ confirmed: false, source: 'DRAFT', draftId: 'd2', revision: 2 }),
        'd2',
      ),
    ).toBe(false)
  })
})

describe('needsPendingAcknowledgement', () => {
  it('is true when any paragraph still needs confirmation', () => {
    expect(
      needsPendingAcknowledgement(
        draft({
          paragraphs: [
            { orderNo: 1, text: '一', sourceQuote: '甲', needsConfirmation: false },
            { orderNo: 2, text: '二', sourceQuote: '乙', needsConfirmation: true },
          ],
        }),
      ),
    ).toBe(true)
  })

  it('is false when all paragraphs are grounded or there is no draft', () => {
    expect(needsPendingAcknowledgement(draft())).toBe(false)
    expect(needsPendingAcknowledgement(draft({ paragraphs: [] }))).toBe(false)
    expect(needsPendingAcknowledgement(null)).toBe(false)
    expect(needsPendingAcknowledgement(undefined)).toBe(false)
  })
})

describe('toRevisePayload', () => {
  it('uses the current draft version as baseVersion and trims edited fields', () => {
    const current = draft({ version: 3 })
    const payload = toRevisePayload(
      current,
      '  新标题  ',
      [
        { text: '  第一段  ', sourceQuote: '  出处一  ' },
        { text: '第二段', sourceQuote: '出处二' },
        { text: '   ', sourceQuote: '' },
      ],
    )

    expect(payload).toEqual({
      baseVersion: 3,
      title: '新标题',
      paragraphs: [
        { text: '第一段', sourceQuote: '出处一' },
        { text: '第二段', sourceQuote: '出处二' },
        { text: '', sourceQuote: '' },
      ],
    })
  })
})
