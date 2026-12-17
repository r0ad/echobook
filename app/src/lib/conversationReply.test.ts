import { describe, expect, it } from 'vitest'
import { conversationReplyPresentation } from './conversationReply'

describe('conversationReplyPresentation', () => {
  it('streams an assistant follow-up from an empty placeholder', () => {
    expect(
      conversationReplyPresentation({
        role: 'assistant',
        content: '那时的早饭，除了稀饭糊糊，还吃过别的吗？',
      }),
    ).toEqual({ content: '', stream: true })
  })

  it('shows the system closing immediately without reloading it through the stream', () => {
    expect(
      conversationReplyPresentation({
        role: 'system',
        content: '今天先到这，你讲的这些我都记下了。下次想接着讲，随时点开。',
      }),
    ).toEqual({
      content: '今天先到这，你讲的这些我都记下了。下次想接着讲，随时点开。',
      stream: false,
    })
  })
})
