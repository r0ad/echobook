import type { Draft, FinalStatus, ParagraphRevision, ReviseDraftPayload } from '../api/types'

export interface FinalSourceSummary {
  confirmedDrafts: number
  confirmedOriginals: number
  pendingOriginal: number
  unavailableDrafts: number
}

/**
 * 按 FinalStatus 映射全书预览来源计数，页面只负责展示文案。
 * unconfirmed + source=DRAFT 是失效草稿引用，不计入“暂按原话”，单独告警。
 */
export function finalSourceSummary(finals: FinalStatus[]): FinalSourceSummary {
  const summary: FinalSourceSummary = {
    confirmedDrafts: 0,
    confirmedOriginals: 0,
    pendingOriginal: 0,
    unavailableDrafts: 0,
  }

  for (const final of finals) {
    if (final.confirmed && final.source === 'DRAFT') {
      summary.confirmedDrafts += 1
    } else if (final.confirmed && final.source === 'ORIGINAL') {
      summary.confirmedOriginals += 1
    } else if (!final.confirmed && final.source === 'DRAFT') {
      summary.unavailableDrafts += 1
    } else if (!final.confirmed && (final.source == null || final.source === 'ORIGINAL')) {
      summary.pendingOriginal += 1
    }
  }

  return summary
}

/** 只有“已确认入书”且指向当前草稿时才返回 true。 */
export function isDraftSelected(
  final: FinalStatus | null | undefined,
  draftId: string | null | undefined,
): boolean {
  return Boolean(
    final?.confirmed &&
      final.source === 'DRAFT' &&
      draftId &&
      final.draftId === draftId,
  )
}

/** 当前草稿只要还有待核对段落，就要求用户显式勾选后才能确认。 */
export function needsPendingAcknowledgement(draft: Draft | null | undefined): boolean {
  return Boolean(draft?.paragraphs.some((paragraph) => paragraph.needsConfirmation))
}

/** 草稿修订请求只带 baseVersion 与标题/段落；不改写正文，交由服务端校验与追加标记。 */
export function toRevisePayload(
  draft: Draft,
  title: string,
  paragraphs: ParagraphRevision[],
): ReviseDraftPayload {
  return {
    baseVersion: draft.version,
    title: title.trim(),
    paragraphs: paragraphs.map((paragraph) => ({
      text: paragraph.text.trim(),
      sourceQuote: paragraph.sourceQuote.trim(),
    })),
  }
}
