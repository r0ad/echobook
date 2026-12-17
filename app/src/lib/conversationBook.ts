import type { Message } from '../api/types'

export const MIN_CONVERSATION_IMPORT_CHARS = 20

export interface ConversationImportPreview {
  words: string[]
  wordCount: number
  ready: boolean
  missing: number
}

export function conversationUserWords(
  messages: readonly Pick<Message, 'role' | 'content'>[],
): string[] {
  return messages
    .filter((message) => message.role === 'user')
    .map((message) => message.content.trim())
    .filter((content) => content.length > 0)
}

export function conversationImportPreview(
  messages: readonly Pick<Message, 'role' | 'content'>[],
): ConversationImportPreview {
  const words = conversationUserWords(messages)
  const wordCount = words.join('\n\n').length
  return {
    words,
    wordCount,
    ready: wordCount >= MIN_CONVERSATION_IMPORT_CHARS,
    missing: Math.max(0, MIN_CONVERSATION_IMPORT_CHARS - wordCount),
  }
}
