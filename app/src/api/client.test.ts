import { describe, expect, it } from 'vitest'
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
