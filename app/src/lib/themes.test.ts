import { describe, expect, it } from 'vitest'
import { themeLabel } from './themes'

describe('themeLabel', () => {
  it('maps the twelve ordered themes to Chinese labels', () => {
    const expected: Record<string, string> = {
      homeland: '故土',
      childhood: '童年',
      parents: '父母',
      schooling: '求学',
      youth: '青春',
      marriage: '成家',
      parenthood: '为人父母',
      career: '职业',
      era: '时代',
      departed: '故人',
      craft: '手艺',
      family_values: '家训',
    }
    for (const [key, label] of Object.entries(expected)) {
      expect(themeLabel(key)).toBe(label)
    }
  })

  it('maps unsorted explicitly', () => {
    expect(themeLabel('unsorted')).toBe('未归类')
  })

  it('falls back to the raw value for unknown themes', () => {
    expect(themeLabel('future_theme')).toBe('future_theme')
  })
})
