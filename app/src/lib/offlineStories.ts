export interface KeyValueStorage {
  getItem(key: string): string | null
  setItem(key: string, value: string): void
  removeItem(key: string): void
}

export interface PendingStory {
  id: string
  content: string
  createdAt: number
}

const DRAFT_PREFIX = 'echobook.story-draft.'
const PENDING_PREFIX = 'echobook.pending-stories.'

function draftKey(bookId: string) {
  return `${DRAFT_PREFIX}${bookId}`
}

function pendingKey(bookId: string) {
  return `${PENDING_PREFIX}${bookId}`
}

export function saveDraft(storage: KeyValueStorage, bookId: string, content: string) {
  if (!content) {
    storage.removeItem(draftKey(bookId))
    return
  }
  storage.setItem(draftKey(bookId), content)
}

export function loadDraft(storage: KeyValueStorage, bookId: string): string {
  return storage.getItem(draftKey(bookId)) ?? ''
}

export function clearDraft(storage: KeyValueStorage, bookId: string) {
  storage.removeItem(draftKey(bookId))
}

export function listPending(storage: KeyValueStorage, bookId: string): PendingStory[] {
  const raw = storage.getItem(pendingKey(bookId))
  if (!raw) return []
  try {
    const parsed = JSON.parse(raw)
    if (!Array.isArray(parsed)) return []
    return parsed.filter(
      (item): item is PendingStory =>
        item &&
        typeof item.id === 'string' &&
        typeof item.content === 'string' &&
        typeof item.createdAt === 'number',
    )
  } catch {
    return []
  }
}

function writePending(storage: KeyValueStorage, bookId: string, items: PendingStory[]) {
  if (items.length === 0) storage.removeItem(pendingKey(bookId))
  else storage.setItem(pendingKey(bookId), JSON.stringify(items))
}

export function enqueuePending(
  storage: KeyValueStorage,
  bookId: string,
  content: string,
  makeId: () => string = () => crypto.randomUUID(),
  now: number = Date.now(),
): PendingStory {
  const items = listPending(storage, bookId)
  const existing = items.find((item) => item.content === content)
  if (existing) return existing
  const item: PendingStory = { id: makeId(), content, createdAt: now }
  writePending(storage, bookId, [...items, item])
  return item
}

export function clearPending(storage: KeyValueStorage, bookId: string, id: string) {
  writePending(
    storage,
    bookId,
    listPending(storage, bookId).filter((item) => item.id !== id),
  )
}

/** 只有离线或拿不到 HTTP 响应时才排队；服务端明确校验失败不自动重试。 */
export function isNetworkFailure(error: unknown, online: boolean): boolean {
  if (!online) return true
  if (error instanceof TypeError) return true
  return typeof error === 'object' && error !== null && 'status' in error && error.status === 0
}
