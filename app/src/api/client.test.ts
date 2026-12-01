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
