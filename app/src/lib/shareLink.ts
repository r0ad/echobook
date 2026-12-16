/**
 * Resolve the server-relative read-only share URL against the origin that serves
 * `/s/*`. A configured API origin wins; otherwise the web bundle shares its origin
 * with the backend (or the dev proxy).
 */
export function resolveShareUrl(serverPath: string, apiBase: string, pageOrigin: string): string {
  const base = (apiBase || pageOrigin).replace(/\/+$/, '')
  return new URL(serverPath, `${base}/`).toString()
}
