import type { DraftFact, FactStatus, FactType, VerificationStatus } from '../api/types'

const FACT_TYPE_LABELS: Record<FactType, string> = {
  NUMBER: '数字',
  DATE: '时间',
  NAME: '人名',
  PLACE: '地名',
  RELATION: '关系',
  ORG: '机构',
  EVENT: '事件',
  OTHER: '其他事实',
}

const FACT_STATUS_LABELS: Record<FactStatus, string> = {
  SUPPORTED: '原话可核对',
  UNVERIFIED: '原话未提及，待确认',
  CONTRADICTED: '与原话不一致',
  UNKNOWN: '无法判断',
}

export function factTypeLabel(type: FactType): string {
  return FACT_TYPE_LABELS[type] ?? '其他事实'
}

export function factStatusLabel(status: FactStatus): string {
  return FACT_STATUS_LABELS[status] ?? '待确认'
}

export function isPendingFact(fact: DraftFact): boolean {
  return fact.resolution === 'PENDING'
}

export function pendingFacts(draft: { pendingFacts?: number; paragraphs?: { facts?: DraftFact[] }[] }): number {
  if (typeof draft.pendingFacts === 'number') return draft.pendingFacts
  return (draft.paragraphs ?? []).reduce(
    (count, paragraph) => count + (paragraph.facts ?? []).filter(isPendingFact).length,
    0,
  )
}

export function verificationLabel(status?: VerificationStatus): string {
  if (status === 'VERIFIED') return '已核对'
  if (status === 'NEEDS_CONFIRMATION') return '含已核对事实，待确认'
  return '有待核对事实'
}

export function factStatusTagType(status: FactStatus): 'success' | 'warning' | 'danger' | 'info' {
  if (status === 'SUPPORTED') return 'success'
  if (status === 'UNVERIFIED' || status === 'CONTRADICTED') return 'warning'
  return 'info'
}

export function cloneMessage(error: unknown): string {
  return error instanceof Error ? error.message : String(error)
}
