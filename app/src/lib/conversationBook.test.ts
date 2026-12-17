import { describe, expect, it } from 'vitest'

import { conversationImportPreview, conversationUserWords } from './conversationBook'

describe('conversationBook', () => {
  it('keeps only the speaker words in order and trims surrounding whitespace', () => {
    const messages = [
      { role: 'user' as const, content: '  我父亲叫张伟。  ' },
      { role: 'assistant' as const, content: '那时候他常做什么？' },
      { role: 'system' as const, content: '今天先到这。' },
      { role: 'user' as const, content: '他常带我去河边钓鱼。' },
      { role: 'user' as const, content: '  \n\t ' },
    ]

    expect(conversationUserWords(messages)).toEqual(['我父亲叫张伟。', '他常带我去河边钓鱼。'])
    expect(messages[0].content).toBe('  我父亲叫张伟。  ')
  })

  it('counts the joined speaker words and requires at least 20 characters', () => {
    const short = conversationImportPreview([{ role: 'user', content: '一二三四五六七八九十' }])
    expect(short).toEqual({ words: ['一二三四五六七八九十'], wordCount: 10, ready: false, missing: 10 })

    const enough = conversationImportPreview([
      { role: 'user', content: ' 一二三四五六七八九十 ' },
      { role: 'assistant', content: '这是一段不会计入的追问内容。' },
      { role: 'user', content: '甲乙丙丁戊己庚辛壬癸' },
    ])
    expect(enough.words).toHaveLength(2)
    expect(enough.wordCount).toBe(22)
    expect(enough.ready).toBe(true)
    expect(enough.missing).toBe(0)
  })

  it('is not ready without any speaker words even if the conversation is long', () => {
    const preview = conversationImportPreview([
      { role: 'assistant', content: '这是一段很长的助手问题，不应该被当作讲述收进书里。' },
      { role: 'system', content: '这是一段很长的会话收尾消息，同样不计入原话。' },
    ])
    expect(preview).toEqual({ words: [], wordCount: 0, ready: false, missing: 20 })
  })
})
