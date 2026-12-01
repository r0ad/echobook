import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { describe, expect, it } from 'vitest'

const tokensPath = fileURLToPath(new URL('./tokens.css', import.meta.url))

const required = [
  '--eb-paper',
  '--eb-surface',
  '--eb-ink',
  '--eb-muted',
  '--eb-primary',
  '--eb-line',
  '--eb-radius',
  '--eb-shadow',
  '--eb-font-display',
  '--eb-font-body',
  '--el-color-primary',
]

describe('design tokens', () => {
  it('defines the shared visual tokens and maps Element Plus', () => {
    const css = readFileSync(tokensPath, 'utf8')
    for (const token of required) {
      expect(css, `missing ${token}`).toContain(`${token}:`)
    }
    expect(css).toContain('--el-color-primary: var(--eb-primary)')
    expect(css).toContain('--el-font-family: var(--eb-font-body)')
  })
})
