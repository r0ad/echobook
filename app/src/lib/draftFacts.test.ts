import { describe, expect, it } from 'vitest'
import { factStatusLabel, factTypeLabel, isPendingFact, pendingFacts } from './draftFacts'
import type { DraftFact } from '../api/types'

const fact: DraftFact = {
  id: 'f1',
  paragraphId: 'p1',
  orderNo: 1,
  type: 'NUMBER',
  value: '两个',
  status: 'UNVERIFIED',
  evidence: null,
  resolution: 'PENDING',
  resolvedBy: null,
  resolvedAt: null,
}

describe('draftFacts', () => {
  it('shows readable labels for fact type and status', () => {
    expect(factTypeLabel('NUMBER')).toBe('数字')
    expect(factStatusLabel('CONTRADICTED')).toBe('与原话不一致')
    expect(factStatusLabel('UNVERIFIED')).toBe('原话未提及，待确认')
  })

  it('prefers server pending count and falls back to counting pending facts', () => {
    expect(pendingFacts({ pendingFacts: 2, paragraphs: [] })).toBe(2)
    expect(pendingFacts({ paragraphs: [{ facts: [fact] }, { facts: [{ ...fact, id: 'f2', resolution: 'CONFIRMED' }] }] })).toBe(1)
  })

  it('treats only PENDING resolution as pending', () => {
    expect(isPendingFact(fact)).toBe(true)
    expect(isPendingFact({ ...fact, resolution: 'CORRECTED' })).toBe(false)
  })
})
