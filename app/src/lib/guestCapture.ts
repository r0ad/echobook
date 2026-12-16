export const GUEST_STORY_MIN = 20
export const GUEST_STORY_MAX = 5000

export function guestCharacterCount(text: string): number {
  return text.trim().length
}

export function guestLengthHint(text: string): string {
  const count = guestCharacterCount(text)
  if (count === 0) return '想到哪里，就写到哪里。至少写 20 个字。'
  if (count < GUEST_STORY_MIN) return `还差 ${GUEST_STORY_MIN - count} 个字。`
  if (count > GUEST_STORY_MAX) return `最多 5000 字，请再精简 ${count - GUEST_STORY_MAX} 个字。`
  return `已经写了 ${count} 个字，可以交给了。`
}

export function guestCanSubmit(text: string, submitting = false): boolean {
  const count = guestCharacterCount(text)
  return !submitting && count >= GUEST_STORY_MIN && count <= GUEST_STORY_MAX
}

export function buildCaptureLink(token: string, origin: string, pathname: string): string {
  return `${origin}${pathname}#/capture/${encodeURIComponent(token)}`
}

export function formatInviteExpiry(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return '时间未知'
  const hour = String(date.getHours()).padStart(2, '0')
  const minute = String(date.getMinutes()).padStart(2, '0')
  return `${date.getMonth() + 1}月${date.getDate()}日 ${hour}:${minute}`
}
