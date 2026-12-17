import type {
  AccountDeletion,
  MetaInfo,
  Asset,
  AuditLogEntry,
  ActiveCaptureInviteList,
  AuthSession,
  AuthUser,
  Book,
  CreatedCaptureInvite,
  Conversation,
  ConversationDetail,
  ConversationTurn,
  Draft,
  DraftFacts,
  DraftVersion,
  FinalStatus,
  GuestStoryReceipt,
  Memory,
  Outline,
  PreviewResult,
  PublicCaptureInvite,
  ShareLink,
  ShareLinkSummary,
  ReviseDraftPayload,
  Story,
  TrashedBook,
} from './types'

import { API_BASE_STORAGE_KEY, DESKTOP_DEFAULT_API_BASE, resolveApiBase } from '../lib/endpoint'
import { clearSession, getToken, UNAUTHORIZED_EVENT } from '../lib/session'

function isTauriDesktop(): boolean {
  return typeof window !== 'undefined' && '__TAURI_INTERNALS__' in window
}

/** 每次请求现算：设置对话框保存后即时生效，无需刷新。 */
export function apiBaseUrl(): string {
  let stored = ''
  try {
    stored = localStorage.getItem(API_BASE_STORAGE_KEY) || ''
  } catch {
    // 非浏览器环境（如单元测试）按未配置处理。
  }
  const desktopDefault = isTauriDesktop() ? DESKTOP_DEFAULT_API_BASE : undefined
  return resolveApiBase(stored, import.meta.env.VITE_API_BASE_URL, desktopDefault)
}
export interface ProbeResult {
  ok: boolean
  message: string
}

/** 只探测，不保存：让用户在写入 localStorage 前确认地址可达。 */
export async function probeServer(base: string): Promise<ProbeResult> {
  const root = base.trim().replace(/\/+$/, '')
  if (!/^https?:\/\//i.test(root)) {
    return { ok: false, message: '地址需要以 http:// 或 https:// 开头' }
  }
  const controller = new AbortController()
  const timer = setTimeout(() => controller.abort(), 5000)
  try {
    const response = await fetch(`${root}/api/v1/meta`, {
      signal: controller.signal,
      headers: { Accept: 'application/json' },
    })
    if (!response.ok) {
      return { ok: false, message: `HTTP ${response.status}` }
    }
    const body = (await response.json().catch(() => null)) as
      | { data?: { app?: string; version?: string } }
      | null
    const app = body?.data?.app || ''
    const version = body?.data?.version || ''
    if (!app) {
      return { ok: false, message: '响应不是回声册接口' }
    }
    const label = app === 'echobook' ? '回声册' : app
    return { ok: true, message: `连接成功 · ${label} ${version || '未知版本'}` }
  } catch {
    return {
      ok: false,
      message: controller.signal.aborted
        ? '连接超时（5 秒）'
        : '网络不可达，检查地址与后端是否启动',
    }
  } finally {
    clearTimeout(timer)
  }
}

interface Envelope<T> {
  code: string
  message: string
  data: T
  requestId: string
}

export class ApiError extends Error {
  readonly code: string
  readonly status: number
  readonly requestId: string

  constructor(message: string, code: string, status: number, requestId: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
    this.status = status
    this.requestId = requestId
  }

  get display(): string {
    const parts = [this.message]
    if (this.code) parts.push(`（${this.code}）`)
    if (this.requestId) parts.push(`请求号 ${this.requestId}`)
    return parts.join(' ')
  }
}

function authHeaders(extra: Record<string, string> = {}): Record<string, string> {
  const token = getToken()
  return token ? { Authorization: `Bearer ${token}`, ...extra } : { ...extra }
}

function isAuthEndpoint(path: string): boolean {
  return path.startsWith('/api/v1/auth/')
}

function handleUnauthorized(): void {
  clearSession()
  try {
    window.dispatchEvent(new Event(UNAUTHORIZED_EVENT))
  } catch {
    // ignore
  }
}

async function parseError(response: Response): Promise<ApiError> {
  let code = `HTTP_${response.status}`
  let message = `请求失败（${response.status}）`
  let requestId = response.headers.get('X-Request-Id') || ''
  try {
    const body = await response.json()
    code = body.code || code
    message = body.message || message
    requestId = body.requestId || requestId
  } catch {
    // keep defaults
  }
  return new ApiError(message, code, response.status, requestId)
}

async function request<T>(
  path: string,
  init: RequestInit = {},
  includeAuth = true,
): Promise<T> {
  const headers: Record<string, string> = {
    'Content-Type': 'application/json',
    ...(init.headers as Record<string, string> | undefined),
  }
  const response = await fetch(`${apiBaseUrl()}${path}`, {
    ...init,
    headers: includeAuth ? authHeaders(headers) : headers,
  })
  if (!response.ok) {
    if (response.status === 401 && !isAuthEndpoint(path)) handleUnauthorized()
    throw await parseError(response)
  }
  if (response.status === 204) return undefined as T
  const body = (await response.json()) as Envelope<T>
  if (body.code !== '0') {
    throw new ApiError(body.message, body.code, response.status, body.requestId)
  }
  return body.data
}

/** Public invitation calls never attach stale credentials or trigger the login redirect. */
async function publicRequest<T>(path: string, init: RequestInit = {}): Promise<T> {
  const response = await fetch(`${apiBaseUrl()}${path}`, {
    ...init,
    headers: {
      'Content-Type': 'application/json',
      ...(init.headers as Record<string, string> | undefined),
    },
  })
  if (!response.ok) throw await parseError(response)
  const body = (await response.json()) as Envelope<T>
  if (body.code !== '0') {
    throw new ApiError(body.message, body.code, response.status, body.requestId)
  }
  return body.data
}

export const api = {
  meta: () => request<MetaInfo>('/api/v1/meta'),
  register: (email: string, password: string, displayName: string) =>
    request<AuthSession>('/api/v1/auth/register', {
      method: 'POST',
      body: JSON.stringify({ email, password, displayName }),
    }),

  login: (email: string, password: string) =>
    request<AuthSession>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password }),
    }),

  logout: () => request<void>('/api/v1/auth/logout', { method: 'POST' }),

  me: () => request<AuthUser>('/api/v1/auth/me'),

  deleteAccount: (password: string) =>
    request<AccountDeletion>('/api/v1/auth/account', {
      method: 'DELETE',
      body: JSON.stringify({ password }),
    }),

  restoreAccount: (email: string, password: string) =>
    request<AuthSession>(
      '/api/v1/auth/account/restore',
      { method: 'POST', body: JSON.stringify({ email, password }) },
      false,
    ),
  listAuditLogs: (limit = 50) =>
    request<AuditLogEntry[]>(`/api/v1/audit-logs?limit=${encodeURIComponent(limit)}`),

  listBooks: () => request<Book[]>('/api/v1/books'),

  createBook: (title: string, subtitle = '', dedication = '') =>
    request<Book>('/api/v1/books', {
      method: 'POST',
      body: JSON.stringify({ title, subtitle, dedication }),
    }),

  getBook: (bookId: string) => request<Book>(`/api/v1/books/${bookId}`),

  listMembers: (bookId: string) => request<import('./types').BookMember[]>(`/api/v1/books/${bookId}/members`),

  addMember: (bookId: string, email: string, role: import('./types').MemberRole) =>
    request<import('./types').BookMember>(`/api/v1/books/${bookId}/members`, {
      method: 'POST',
      body: JSON.stringify({ email, role }),
    }),

  changeMemberRole: (bookId: string, userId: string, role: import('./types').MemberRole) =>
    request<import('./types').BookMember>(`/api/v1/books/${bookId}/members/${userId}`, {
      method: 'PUT',
      body: JSON.stringify({ role }),
    }),

  removeMember: (bookId: string, userId: string) =>
    request<void>(`/api/v1/books/${bookId}/members/${userId}`, { method: 'DELETE' }),

  createInvite: (bookId: string, role: import('./types').MemberRole, expiresInHours = 72) =>
    request<import('./types').BookInviteCreated>(`/api/v1/books/${bookId}/invites`, {
      method: 'POST',
      body: JSON.stringify({ role, expiresInHours }),
    }),

  acceptInvite: (token: string) =>
    request<{ bookId: string }>(`/api/v1/invites/${encodeURIComponent(token)}/accept`, { method: 'POST' }),

  deleteBook: (bookId: string) => request<void>(`/api/v1/books/${bookId}`, { method: 'DELETE' }),

  listTrashedBooks: () => request<TrashedBook[]>('/api/v1/books/trash'),

  trashBook: (bookId: string) =>
    request<TrashedBook>(`/api/v1/books/${bookId}:trash`, { method: 'POST' }),

  restoreBook: (bookId: string) =>
    request<void>(`/api/v1/books/${bookId}:restore`, { method: 'POST' }),

  exportBook: async (bookId: string): Promise<Blob> => {
    const response = await fetch(`${apiBaseUrl()}/api/v1/books/${bookId}/export`, {
      headers: authHeaders(),
    })
    if (!response.ok) {
      if (response.status === 401) handleUnauthorized()
      throw await parseError(response)
    }
    return response.blob()
  },

  exportArchive: async (bookId: string): Promise<Blob> => {
    const response = await fetch(
      `${apiBaseUrl()}/api/v1/books/${encodeURIComponent(bookId)}/archive`,
      { headers: authHeaders() },
    )
    if (!response.ok) {
      if (response.status === 401) handleUnauthorized()
      throw await parseError(response)
    }
    return response.blob()
  },

  listStories: (bookId: string) => request<Story[]>(`/api/v1/books/${bookId}/stories`),

  addStory: (bookId: string, content: string, idempotencyKey?: string) =>
    request<Story>(`/api/v1/books/${bookId}/stories`, {
      method: 'POST',
      headers: idempotencyKey ? { 'Idempotency-Key': idempotencyKey } : undefined,
      body: JSON.stringify({ content }),
    }),

  createCaptureInvite: (bookId: string) =>
    request<CreatedCaptureInvite>(`/api/v1/books/${bookId}/capture-invites`, { method: 'POST' }),

  listCaptureInvites: (bookId: string) =>
    request<ActiveCaptureInviteList>(`/api/v1/books/${bookId}/capture-invites`),

  revokeCaptureInvite: (bookId: string, inviteId: string) =>
    request<void>(
      `/api/v1/books/${bookId}/capture-invites/${encodeURIComponent(inviteId)}`,
      { method: 'DELETE' },
    ),

  getCaptureInvite: (token: string) =>
    publicRequest<PublicCaptureInvite>(`/api/v1/public/capture-invites/${encodeURIComponent(token)}`),

  submitGuestStory: (token: string, content: string) =>
    publicRequest<GuestStoryReceipt>(
      `/api/v1/public/capture-invites/${encodeURIComponent(token)}/stories`,
      { method: 'POST', body: JSON.stringify({ content }) },
    ),

  uploadAsset: async (bookId: string, file: File, idempotencyKey?: string): Promise<Asset> => {
    const form = new FormData()
    form.append('file', file)
    const response = await fetch(`${apiBaseUrl()}/api/v1/books/${bookId}/assets`, {
      method: 'POST',
      headers: idempotencyKey
        ? { ...authHeaders(), 'Idempotency-Key': idempotencyKey }
        : authHeaders(),
      body: form,
    })
    if (!response.ok) throw await parseError(response)
    const body = (await response.json()) as Envelope<Asset>
    if (body.code !== '0') throw new ApiError(body.message, body.code, response.status, body.requestId)
    return body.data
  },

  listAssets: (bookId: string) => request<Asset[]>(`/api/v1/books/${bookId}/assets`),

  /** 照片字节接口需要 Bearer 鉴权，不能直接塞进 <img src>。 */
  assetBlob: async (path: string): Promise<Blob> => {
    if (!path.startsWith('/') || path.startsWith('//')) {
      throw new ApiError('照片地址必须是同源 API 路径', 'EB-40001', 0, '')
    }
    const base = apiBaseUrl()
    const fallbackOrigin = 'http://localhost'
    const pageOrigin =
      typeof window !== 'undefined' && window.location ? window.location.origin : fallbackOrigin
    const baseUrl = new URL(base || pageOrigin)
    const target = new URL(`${base}${path}`, baseUrl)
    if (target.origin !== baseUrl.origin) {
      throw new ApiError('照片地址必须是同源 API 路径', 'EB-40001', 0, '')
    }
    const requestUrl = base ? target.toString() : `${target.pathname}${target.search}`
    const response = await fetch(requestUrl, {
      headers: authHeaders(),
    })
    if (!response.ok) {
      if (response.status === 401) handleUnauthorized()
      throw await parseError(response)
    }
    return await response.blob()
  },

  createConversation: (bookId: string) =>
    request<Conversation>(`/api/v1/books/${bookId}/conversations`, {
      method: 'POST',
      body: JSON.stringify({}),
    }),

  getConversation: (conversationId: string) =>
    request<ConversationDetail>(`/api/v1/conversations/${conversationId}`),

  postMessage: (conversationId: string, content: string) =>
    request<ConversationTurn>(`/api/v1/conversations/${conversationId}/messages`, {
      method: 'POST',
      body: JSON.stringify({ content }),
    }),

  pauseConversation: (conversationId: string) =>
    request<Conversation>(`/api/v1/conversations/${conversationId}:pause`, { method: 'POST' }),

  importConversationToBook: (conversationId: string) =>
    request<Story[]>(`/api/v1/conversations/${conversationId}:import-to-book`, { method: 'POST' }),

  extractMemories: (storyId: string) =>
    request<Memory[]>(`/api/v1/stories/${storyId}:extract-memories`, { method: 'POST' }),

  listMemories: (bookId: string, status?: string) =>
    request<Memory[]>(
      `/api/v1/books/${bookId}/memories${status ? `?status=${encodeURIComponent(status)}` : ''}`,
    ),

  confirmMemory: (memoryId: string) =>
    request<Memory>(`/api/v1/memories/${memoryId}:confirm`, { method: 'POST' }),

  dismissMemory: (memoryId: string) =>
    request<Memory>(`/api/v1/memories/${memoryId}:dismiss`, { method: 'POST' }),

  listMemoryConflicts: (bookId: string) =>
    request<import('./types').MemoryConflictGroup[]>(`/api/v1/books/${bookId}/memory-conflicts`),

  resolveMemoryConflict: (memoryId: string) =>
    request<Memory>(`/api/v1/memories/${memoryId}:resolve-conflict`, { method: 'POST' }),

  generateDraft: (storyId: string) =>
    request<Draft>(`/api/v1/stories/${storyId}:generate-draft`, { method: 'POST' }),

  getDraft: (draftId: string) => request<Draft>(`/api/v1/drafts/${draftId}`),

  listDrafts: (storyId: string) => request<DraftVersion[]>(`/api/v1/stories/${storyId}/drafts`),

  reviseDraft: (bookId: string, draftId: string, payload: ReviseDraftPayload) =>
    request<Draft>(`/api/v1/books/${bookId}/drafts/${draftId}:revise`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  getDraftFacts: (draftId: string) => request<DraftFacts>(`/api/v1/drafts/${draftId}/facts`),

  resolveDraftFact: (
    draftId: string,
    payload: {
      factId: string
      action: 'confirm' | 'correct' | 'remove'
      correctedText?: string
      baseVersion: number
    },
  ) =>
    request<Draft>(`/api/v1/drafts/${draftId}:resolve-fact`, {
      method: 'POST',
      body: JSON.stringify(payload),
    }),

  confirmFinal: (
    bookId: string,
    storyId: string,
    payload: { source: 'ORIGINAL' } | { source: 'DRAFT'; draftId: string },
  ) =>
    request<FinalStatus>(`/api/v1/books/${bookId}/stories/${storyId}/final`, {
      method: 'PUT',
      body: JSON.stringify(payload),
    }),

  listFinals: (bookId: string) => request<FinalStatus[]>(`/api/v1/books/${bookId}/finals`),

  createShareLink: (bookId: string, draftId: string) =>
    request<ShareLink>(`/api/v1/books/${bookId}/drafts/${draftId}/share-links`, {
      method: 'POST',
    }),
  revokeShareLink: (bookId: string, id: string) =>
    request<void>(`/api/v1/books/${bookId}/share-links/${id}`, {
      method: 'DELETE',
    }),
  listShareLinks: (bookId: string) =>
    request<ShareLinkSummary[]>(`/api/v1/books/${bookId}/share-links`),

  generateOutline: (bookId: string) =>
    request<Outline>(`/api/v1/books/${bookId}/outline:generate`, { method: 'POST' }),

  reviseOutline: (
    bookId: string,
    chapters: { theme: string; title: string; storyIds: string[] }[],
    baseVersion?: number,
  ) =>
    request<Outline>(`/api/v1/books/${bookId}/outline`, {
      method: 'PUT',
      body: JSON.stringify({ ...(baseVersion === undefined ? {} : { baseVersion }), chapters }),
    }),

  getOutline: (bookId: string, version?: number) =>
    request<Outline>(`/api/v1/books/${bookId}/outline${version ? `?version=${version}` : ''}`),

  renderPreview: async (bookId: string): Promise<PreviewResult> => {
    const response = await fetch(`${apiBaseUrl()}/api/v1/books/${bookId}:render-preview`, {
      method: 'POST',
      headers: authHeaders(),
    })
    if (!response.ok) throw await parseError(response)
    const pages = Number(response.headers.get('X-Preview-Pages') || '0')
    const unoutlinedStories = Number(response.headers.get('X-Preview-Unoutlined-Stories') || '0')
    return { blob: await response.blob(), pages, unoutlinedStories }
  },

}

export interface StreamHandlers {
  onState?: (state: string) => void
  onDelta?: (text: string) => void
  onDone?: (messageId: string) => void
  onError?: (error: Error) => void
}

/** 读取服务端 SSE（conversation.state / message.delta / message.done）。 */
export async function streamConversation(
  conversationId: string,
  handlers: StreamHandlers,
  signal?: AbortSignal,
): Promise<void> {
  const response = await fetch(`${apiBaseUrl()}/api/v1/conversations/${conversationId}/stream`, {
    headers: authHeaders({ Accept: 'text/event-stream' }),
    signal,
  })
  if (!response.ok) throw await parseError(response)
  if (!response.body) throw new Error('浏览器不支持流式响应')

  const reader = response.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let eventName = ''

  const dispatch = (event: string, data: string) => {
    let payload: Record<string, unknown> = {}
    try {
      payload = data ? JSON.parse(data) : {}
    } catch {
      return
    }
    if (event === 'conversation.state') handlers.onState?.(String(payload.state ?? ''))
    if (event === 'message.delta') handlers.onDelta?.(String(payload.text ?? ''))
    if (event === 'message.done') handlers.onDone?.(String(payload.messageId ?? ''))
  }

  try {
    while (true) {
      const { done, value } = await reader.read()
      if (done) break
      buffer += decoder.decode(value, { stream: true })
      let index = buffer.indexOf('\n\n')
      while (index >= 0) {
        const chunk = buffer.slice(0, index)
        buffer = buffer.slice(index + 2)
        eventName = ''
        for (const line of chunk.split('\n')) {
          if (line.startsWith('event:')) eventName = line.slice(6).trim()
          else if (line.startsWith('data:')) dispatch(eventName, line.slice(5).trim())
        }
        index = buffer.indexOf('\n\n')
      }
    }
  } catch (error) {
    if ((error as Error).name !== 'AbortError') handlers.onError?.(error as Error)
  }
}
