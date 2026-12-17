import type { Message } from '../api/types'

export function conversationReplyPresentation(
  reply: Pick<Message, 'role' | 'content'>,
): { content: string; stream: boolean } {
  if (reply.role === 'assistant') {
    return { content: '', stream: true }
  }
  return { content: reply.content, stream: false }
}
