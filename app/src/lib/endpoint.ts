/**
 * 后端地址解析。
 *
 * 优先级：运行期保存的地址（localStorage）→ 构建期 VITE_API_BASE_URL → 空串（相对路径，交给 Vite 代理）。
 * 空串表示同源请求；地址必须是 http(s)，否则视为未配置。
 */
export const API_BASE_STORAGE_KEY = 'echobook.apiBaseUrl'

export function resolveApiBase(stored?: string, env?: string): string {
  return normalize(stored) || normalize(env) || ''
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
