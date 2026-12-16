import { describe, expect, it } from 'vitest'
import {
  clearDraft,
  clearPending,
  enqueuePending,
  isNetworkFailure,
  listPending,
  loadDraft,
  saveDraft,
} from './offlineStories'

function memoryStorage() {
  const data = new Map<string, string>()
  return {
    getItem: (key: string) => data.get(key) ?? null,
    setItem: (key: string, value: string) => void data.set(key, value),
    removeItem: (key: string) => void data.delete(key),
  }
}

describe('offline story draft', () => {
  it('keeps drafts separate per book and clears only the requested book', () => {
    const storage = memoryStorage()
    saveDraft(storage, 'book-a', '那年夏天的电影院')
    saveDraft(storage, 'book-b', '另一本书的草稿')

    expect(loadDraft(storage, 'book-a')).toBe('那年夏天的电影院')
    clearDraft(storage, 'book-a')
    expect(loadDraft(storage, 'book-a')).toBe('')
    expect(loadDraft(storage, 'book-b')).toBe('另一本书的草稿')
  })

  it('queues failed stories with stable ids and removes them after sync', () => {
    const storage = memoryStorage()
    const first = enqueuePending(storage, 'book-a', '第一段离线讲述', () => 'id-1', 100)
    enqueuePending(storage, 'book-a', '第二段离线讲述', () => 'id-2', 200)

    expect(first.id).toBe('id-1')
    expect(listPending(storage, 'book-a').map((item) => item.content)).toEqual([
      '第一段离线讲述',
      '第二段离线讲述',
    ])
    clearPending(storage, 'book-a', 'id-1')
    expect(listPending(storage, 'book-a').map((item) => item.id)).toEqual(['id-2'])
  })

  it('recognises offline and network failures but not validation failures', () => {
    expect(isNetworkFailure(new TypeError('Failed to fetch'), true)).toBe(true)
    expect(isNetworkFailure({ status: 0 }, false)).toBe(true)
    expect(isNetworkFailure({ status: 422 }, true)).toBe(false)
  })
})
