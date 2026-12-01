import { describe, expect, it } from 'vitest'

import { resolveApiBase } from './endpoint'

describe('resolveApiBase', () => {
  it('prefers the stored runtime address', () => {
    expect(resolveApiBase('http://127.0.0.1:18080', 'https://build.example')).toBe(
      'http://127.0.0.1:18080',
    )
  })

  it('falls back to the build-time address', () => {
    expect(resolveApiBase('', 'https://api.example.com/')).toBe('https://api.example.com')
  })

  it('returns empty string when neither is set', () => {
    expect(resolveApiBase(undefined, undefined)).toBe('')
    expect(resolveApiBase('', '')).toBe('')
  })

  it('ignores values that are not http(s) URLs', () => {
    expect(resolveApiBase('not-a-url', 'ftp://x')).toBe('')
    expect(resolveApiBase('javascript:alert(1)', 'https://ok.example')).toBe(
      'https://ok.example',
    )
  })

  it('strips trailing slashes', () => {
    expect(resolveApiBase('http://localhost:8080////')).toBe('http://localhost:8080')
  })

  it('uses the desktop default only when nothing is configured', () => {
    const desktop = 'http://127.0.0.1:18080'
    expect(resolveApiBase(undefined, undefined, desktop)).toBe(desktop)
    expect(resolveApiBase('http://saved.example', undefined, desktop)).toBe('http://saved.example')
    expect(resolveApiBase(undefined, 'https://env.example', desktop)).toBe('https://env.example')
  })
})
