import { describe, expect, it } from 'vitest'

import { resolveShareUrl } from './shareLink'

describe('resolveShareUrl', () => {
  it('resolves the server-relative link against an explicitly configured API origin', () => {
    expect(
      resolveShareUrl('/s/plain-token', 'http://127.0.0.1:18080', 'http://tauri.localhost'),
    ).toBe('http://127.0.0.1:18080/s/plain-token')
  })

  it('uses the page origin when the API is served from the same origin', () => {
    expect(resolveShareUrl('/s/plain-token', '', 'https://echobook.example')).toBe(
      'https://echobook.example/s/plain-token',
    )
  })

  it('normalizes a trailing slash on the API base', () => {
    expect(resolveShareUrl('/s/plain-token', 'http://127.0.0.1:18080/', 'http://tauri.localhost')).toBe(
      'http://127.0.0.1:18080/s/plain-token',
    )
  })
})
