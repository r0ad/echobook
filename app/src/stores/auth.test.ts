import { beforeEach, describe, expect, it, vi } from 'vitest'
import { createPinia, setActivePinia } from 'pinia'

const { apiMock } = vi.hoisted(() => ({
  apiMock: {
    login: vi.fn(),
    register: vi.fn(),
    logout: vi.fn(),
    me: vi.fn(),
    deleteAccount: vi.fn(),
    restoreAccount: vi.fn(),
  },
}))

vi.mock('../api/client', () => ({ api: apiMock }))

import { useAuthStore } from './auth'

const user = { id: 'u1', email: 'demo@echobook.local', displayName: '小林' }

function sessionStorageStub() {
  const values = new Map<string, string>()
  vi.stubGlobal('localStorage', {
    getItem: (key: string) => values.get(key) ?? null,
    setItem: (key: string, value: string) => values.set(key, value),
    removeItem: (key: string) => values.delete(key),
  })
  return values
}

describe('auth store account deletion', () => {
  let storage: Map<string, string>

  beforeEach(() => {
    vi.clearAllMocks()
    storage = sessionStorageStub()
    setActivePinia(createPinia())
  })

  it('clears the local session after successful deletion', async () => {
    const store = useAuthStore()
    store.apply('old-token', user)
    apiMock.deleteAccount.mockResolvedValue({
      status: 'PENDING_DELETION',
      deletionRequestedAt: '2026-12-16T00:00:00Z',
      deletionDueAt: '2027-01-15T00:00:00Z',
    })

    const result = await store.deleteAccount('password123')

    expect(apiMock.deleteAccount).toHaveBeenCalledWith('password123')
    expect(result.status).toBe('PENDING_DELETION')
    expect(store.token).toBe('')
    expect(store.user).toBeNull()
    expect(storage.size).toBe(0)
  })

  it('keeps the current session when deletion is rejected', async () => {
    const store = useAuthStore()
    store.apply('old-token', user)
    apiMock.deleteAccount.mockRejectedValue(new Error('密码不对'))

    await expect(store.deleteAccount('wrong')).rejects.toThrow('密码不对')

    expect(store.token).toBe('old-token')
    expect(store.user).toEqual(user)
    expect(storage.get('echobook.token')).toBe('old-token')
    expect(store.error).toBe('密码不对')
    expect(store.loading).toBe(false)
  })

  it('stores and returns the restored session', async () => {
    const store = useAuthStore()
    apiMock.restoreAccount.mockResolvedValue({ token: 'new-token', user })

    await store.restoreAccount('demo@echobook.local', 'password123')

    expect(apiMock.restoreAccount).toHaveBeenCalledWith('demo@echobook.local', 'password123')
    expect(store.token).toBe('new-token')
    expect(store.user).toEqual(user)
    expect(storage.get('echobook.token')).toBe('new-token')
    expect(storage.get('echobook.user')).toBe(JSON.stringify(user))
    expect(store.error).toBe('')
    expect(store.loading).toBe(false)
  })
})
