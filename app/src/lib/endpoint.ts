/**
 * 后端地址解析。
 *
 * 优先级：运行期保存的地址（localStorage）→ 构建期 VITE_API_BASE_URL → 桌面默认地址 → 空串。
 * 空串表示同源请求；地址必须是 http(s)，否则视为未配置。
 */
export const API_BASE_STORAGE_KEY = 'echobook.apiBaseUrl'

export const DESKTOP_DEFAULT_API_BASE = 'http://127.0.0.1:18080'

export function resolveApiBase(stored?: string, env?: string, desktopDefault?: string): string {
  return normalize(stored) || normalize(env) || normalize(desktopDefault) || ''
}

function normalize(value?: string): string {
  const raw = (value || '').trim()
  if (!raw) return ''
  if (!/^https?:\/\//i.test(raw)) return ''
  try {
    // 只接受带主机名的绝对地址；防止 "http://" 之类的半截值。
    const parsed = new URL(raw)
    if (!parsed.hostname) return ''
    return raw.replace(/\/+$/, '')
  } catch {
    return ''
  }
}
