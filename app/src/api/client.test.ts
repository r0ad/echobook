import { describe, expect, it, vi } from 'vitest'
import { ApiError } from './client'

describe('ApiError', () => {
  it('shows message, code and request id', () => {
    const error = new ApiError('书名不能为空', 'EB-40001', 400, 'req-123')
    expect(error.display).toBe('书名不能为空 （EB-40001） 请求号 req-123')
  })

  it('omits empty parts', () => {
    const error = new ApiError('网络不可用', '', 0, '')
    expect(error.display).toBe('网络不可用')
  })
})

describe('probeServer', () => {
  it('reports app name and version for a reachable server', async () => {
    const calls: string[] = []
    globalThis.fetch = (async (input: RequestInfo | URL) => {
      calls.push(String(input))
      return new Response(JSON.stringify({ code: '0', message: 'ok', data: { app: 'echobook', version: '0.1.0' }, requestId: 'r1' }), { status: 200 })
    }) as typeof fetch
    const { probeServer } = await import('./client')
    const result = await probeServer('http://127.0.0.1:18080/')
    expect(result.ok).toBe(true)
    expect(result.message).toContain('回声册')
    expect(result.message).toContain('0.1.0')
    expect(calls[0]).toBe('http://127.0.0.1:18080/api/v1/meta')
  })

  it('reports HTTP status on failure', async () => {
    globalThis.fetch = (async () => new Response('nope', { status: 503 })) as typeof fetch
    const { probeServer } = await import('./client')
    const result = await probeServer('http://127.0.0.1:19999')
    expect(result.ok).toBe(false)
    expect(result.message).toContain('503')
  })
})

describe('meta', () => {
  it('returns ai mode and model', async () => {
    globalThis.fetch = (async () =>
      new Response(
        JSON.stringify({
          code: '0',
          message: 'ok',
          data: { app: 'echobook', version: '0.1.0', ai: { mode: 'stub', model: 'deepseek-v4-flash' } },
          requestId: 'r1',
        }),
        { status: 200 },
      )) as typeof fetch
    const { api } = await import('./client')
    const meta = await api.meta()
    expect(meta.ai?.mode).toBe('stub')
    expect(meta.ai?.model).toBe('deepseek-v4-flash')
  })
})

describe('importConversationToBook', () => {
  it('posts to the conversation import action with the session token', async () => {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-chat' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; method?: string; headers: Headers }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), method: init?.method, headers: new Headers(init?.headers) })
      return new Response(
        JSON.stringify({
          code: '0',
          message: 'ok',
          data: [{ id: 'saved-1' }],
          requestId: 'r-import',
        }),
        { status: 200 },
      )
    }) as typeof fetch
    const { api } = await import('./client')

    const stories = await api.importConversationToBook('c-7')

    expect(stories).toEqual([{ id: 'saved-1' }])
    expect(calls[0].url).toBe('/api/v1/conversations/c-7:import-to-book')
    expect(calls[0].method).toBe('POST')
    expect(calls[0].headers.get('Authorization')).toBe('Bearer tok-chat')
  })
})

describe('assetBlob', () => {
  function stubToken() {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-photo' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
  }

  it('requests the asset with the session token and returns the image bytes', async () => {
    stubToken()
    const calls: { url: string; headers: Headers }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), headers: new Headers(init?.headers) })
      return new Response(new Blob(['image-bytes'], { type: 'image/png' }), {
        status: 200,
        headers: { 'Content-Type': 'image/png' },
      })
    }) as typeof fetch
    const { api } = await import('./client')

    const blob = await api.assetBlob('/api/v1/assets/a1')

    expect(await blob.text()).toBe('image-bytes')
    expect(blob.type).toBe('image/png')
    expect(calls[0].url).toContain('/api/v1/assets/a1')
    expect(calls[0].headers.get('Authorization')).toBe('Bearer tok-photo')
  })

  it('rejects with ApiError when the server refuses the asset', async () => {
    stubToken()
    const dispatchEvent = vi.fn()
    vi.stubGlobal('window', { dispatchEvent })
    globalThis.fetch = (async () =>
      new Response(
        JSON.stringify({ code: 'EB-40101', message: '登录已失效', data: null, requestId: 'r-photo' }),
        { status: 401, headers: { 'Content-Type': 'application/json' } },
      )) as typeof fetch
    const { api } = await import('./client')

    await expect(api.assetBlob('/api/v1/assets/a1')).rejects.toBeInstanceOf(ApiError)
    expect(dispatchEvent).toHaveBeenCalledTimes(1)
    expect(dispatchEvent.mock.calls[0][0].type).toBe('echobook:unauthorized')
  })

  it('never sends the token to a cross-origin or absolute asset URL', async () => {
    stubToken()
    const fetchSpy = vi.fn()
    globalThis.fetch = fetchSpy as unknown as typeof fetch
    const { api } = await import('./client')

    for (const url of ['https://evil.example/a.png', '//evil.example/a.png', '/\\evil.example/a.png']) {
      await expect(api.assetBlob(url)).rejects.toMatchObject({ code: 'EB-40001' })
    }
    expect(fetchSpy).not.toHaveBeenCalled()
  })

  it('no longer exposes a bare asset URL helper', async () => {
    const { api } = await import('./client')
    expect('assetUrl' in api).toBe(false)
  })
})

describe('draft revision and final selection api', () => {
  interface Call {
    url: string
    method: string
    body: unknown
  }

  function mockFetch(data: unknown): Call[] {
    const calls: Call[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      const body = typeof init?.body === 'string' ? JSON.parse(init.body) : undefined
      calls.push({ url: String(input), method: init?.method ?? 'GET', body })
      return new Response(
        JSON.stringify({ code: '0', message: 'ok', data, requestId: 'r1' }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      )
    }) as typeof fetch
    return calls
  }

  it('revises a draft with POST and sends baseVersion plus paragraphs', async () => {
    const calls = mockFetch({ id: 'draft-v2' })
    const { api } = await import('./client')
    const payload = {
      baseVersion: 1,
      title: '田埂上的童年',
      paragraphs: [{ text: '修订正文', sourceQuote: '跟着玩伴在田埂上放过牛' }],
    }

    const result = await api.reviseDraft('book 1', 'draft-1', payload)

    expect(result.id).toBe('draft-v2')
    expect(calls[0].method).toBe('POST')
    expect(calls[0].url).toContain('/api/v1/books/book 1/drafts/draft-1:revise')
    expect(calls[0].body).toEqual(payload)
  })

  it('confirms a draft or original via PUT to the story final endpoint', async () => {
    const calls = mockFetch({ storyId: 's1' })
    const { api } = await import('./client')

    await api.confirmFinal('b1', 's1', { source: 'DRAFT', draftId: 'd2' })
    await api.confirmFinal('b1', 's1', { source: 'ORIGINAL' })

    expect(calls[0]).toMatchObject({
      method: 'PUT',
      body: { source: 'DRAFT', draftId: 'd2' },
    })
    expect(calls[0].url).toContain('/api/v1/books/b1/stories/s1/final')
    expect(calls[1]).toMatchObject({ method: 'PUT', body: { source: 'ORIGINAL' } })
    expect(calls[1].url).toContain('/api/v1/books/b1/stories/s1/final')
  })

  it('lists final statuses with GET', async () => {
    const calls = mockFetch([{ storyId: 's1', confirmed: false }])
    const { api } = await import('./client')

    const finals = await api.listFinals('b1')

    expect(finals).toHaveLength(1)
    expect(calls[0].method).toBe('GET')
    expect(calls[0].url).toContain('/api/v1/books/b1/finals')
    expect(calls[0].body).toBeUndefined()
  })
})

describe('portable archive download', () => {
  it('requests the archive endpoint with the session token and returns zip bytes', async () => {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-archive' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; headers: Headers }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), headers: new Headers(init?.headers) })
      return new Response(new Blob(['zip-bytes'], { type: 'application/zip' }), { status: 200 })
    }) as typeof fetch
    const { api } = await import('./client')

    const blob = await api.exportArchive('book-1')

    expect(await blob.text()).toBe('zip-bytes')
    expect(calls[0].url).toMatch(/\/api\/v1\/books\/book-1\/archive$/)
    expect(calls[0].headers.get('Authorization')).toBe('Bearer tok-archive')
  })
})

describe('preview headers', () => {
  it('reads pages and the unoutlined story count from the rendered PDF response', async () => {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-preview' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; method?: string; authorization: string | null }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({
        url: String(input),
        method: init?.method,
        authorization: new Headers(init?.headers).get('Authorization'),
      })
      return new Response(new Blob(['%PDF-1.7'], { type: 'application/pdf' }), {
        status: 200,
        headers: {
          'Content-Type': 'application/pdf',
          'X-Preview-Pages': '4',
          'X-Preview-Unoutlined-Stories': '2',
        },
      })
    }) as typeof fetch
    const { api } = await import('./client')

    const result = await api.renderPreview('book 1')

    expect(result.pages).toBe(4)
    expect(result.unoutlinedStories).toBe(2)
    expect(await result.blob.text()).toBe('%PDF-1.7')
    expect(calls[0]).toMatchObject({
      url: expect.stringContaining('/api/v1/books/book 1:render-preview'),
      method: 'POST',
      authorization: 'Bearer tok-preview',
    })
  })
})

describe('account deletion api', () => {
  it('sends the current password with DELETE and returns the cooling-off schedule', async () => {
    const calls: { url: string; method: string; body: unknown }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({
        url: String(input),
        method: init?.method ?? 'GET',
        body: typeof init?.body === 'string' ? JSON.parse(init.body) : undefined,
      })
      return new Response(
        JSON.stringify({
          code: '0',
          message: 'ok',
          data: {
            status: 'PENDING_DELETION',
            deletionRequestedAt: '2026-12-16T00:00:00Z',
            deletionDueAt: '2027-01-15T00:00:00Z',
          },
          requestId: 'r1',
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      )
    }) as typeof fetch
    const { api } = await import('./client')

    const result = await api.deleteAccount('password123')

    expect(result).toMatchObject({
      status: 'PENDING_DELETION',
      deletionDueAt: '2027-01-15T00:00:00Z',
    })
    expect(calls[0]).toEqual({
      url: expect.stringContaining('/api/v1/auth/account'),
      method: 'DELETE',
      body: { password: 'password123' },
    })
  })

  it('restores with email and password without sending a stale bearer token', async () => {
    vi.stubGlobal('localStorage', {
      getItem: () => null,
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; method: string; body: unknown; headers: Headers }[] = []
    const session = {
      token: 'new-token',
      user: { id: 'u1', email: 'demo@echobook.local', displayName: '小林' },
    }
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({
        url: String(input),
        method: init?.method ?? 'GET',
        body: typeof init?.body === 'string' ? JSON.parse(init.body) : undefined,
        headers: new Headers(init?.headers),
      })
      return new Response(
        JSON.stringify({ code: '0', message: 'ok', data: session, requestId: 'r2' }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      )
    }) as typeof fetch
    const { api } = await import('./client')

    const result = await api.restoreAccount('demo@echobook.local', 'password123')

    expect(result).toEqual(session)
    expect(calls[0]).toMatchObject({
      url: expect.stringContaining('/api/v1/auth/account/restore'),
      method: 'POST',
      body: { email: 'demo@echobook.local', password: 'password123' },
    })
    expect(calls[0].headers.get('Authorization')).toBeNull()
  })
})

describe('account audit log api', () => {
  it('reads only the current account history with a bounded limit and bearer token', async () => {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-audit' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; method: string; headers: Headers }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), method: init?.method ?? 'GET', headers: new Headers(init?.headers) })
      return new Response(
        JSON.stringify({
          code: '0',
          message: 'ok',
          data: [{ id: 1, action: 'auth.login_succeeded', target: 'user:u1', detail: {}, createdAt: '2026-12-16T07:30:00Z' }],
          requestId: 'r1',
        }),
        { status: 200, headers: { 'Content-Type': 'application/json' } },
      )
    }) as typeof fetch

    const { api } = await import('./client')
    const logs = await api.listAuditLogs(20)

    expect(logs).toHaveLength(1)
    expect(logs[0].action).toBe('auth.login_succeeded')
    expect(calls[0].method).toBe('GET')
    expect(calls[0].url).toContain('/api/v1/audit-logs?limit=20')
    expect(calls[0].headers.get('Authorization')).toBe('Bearer tok-audit')
  })
})

describe('guest invitation management api', () => {
  it('lists active invitations with GET and keeps credentials attached', async () => {
    vi.stubGlobal('localStorage', {
      getItem: (key: string) => (key === 'echobook.token' ? 'tok-owner' : null),
      setItem: () => undefined,
      removeItem: () => undefined,
    })
    const calls: { url: string; method: string; authorization: string | null }[] = []
    const items = [{ id: 'invite-1', createdAt: '2026-12-16T08:00:00Z', expiresAt: '2027-01-15T08:00:00Z' }]
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({
        url: String(input),
        method: init?.method ?? 'GET',
        authorization: new Headers(init?.headers).get('Authorization'),
      })
      return new Response(JSON.stringify({ code: '0', message: 'ok', data: { items }, requestId: 'r1' }), {
        status: 200,
        headers: { 'Content-Type': 'application/json' },
      })
    }) as typeof fetch
    const { api } = await import('./client')

    const result = await api.listCaptureInvites('book 1')

    expect(result.items).toEqual(items)
    expect(calls[0]).toMatchObject({
      method: 'GET',
      authorization: 'Bearer tok-owner',
    })
    expect(calls[0].url).toContain('/api/v1/books/book 1/capture-invites')
  })

  it('revokes an invitation with DELETE and accepts an empty 204 response', async () => {
    const calls: { url: string; method: string }[] = []
    globalThis.fetch = (async (input: RequestInfo | URL, init?: RequestInit) => {
      calls.push({ url: String(input), method: init?.method ?? 'GET' })
      return new Response(null, { status: 204 })
    }) as typeof fetch
    const { api } = await import('./client')

    await expect(api.revokeCaptureInvite('book 1', 'invite/2')).resolves.toBeUndefined()

    expect(calls[0]).toMatchObject({ method: 'DELETE' })
    expect(calls[0].url).toContain('/api/v1/books/book 1/capture-invites/invite%2F2')
  })
})
