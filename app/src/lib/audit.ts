import type { AuditLogEntry } from '../api/types'

const ACTION_LABELS: Record<string, string> = {
  'auth.login_succeeded': '登录成功',
  'auth.login_failed': '登录失败',
}

export function auditActionLabel(action: string): string {
  return ACTION_LABELS[action] ?? '其他安全事件'
}

/**
 * 只翻译明确允许的结果码，不把服务端详情透传到界面，避免将内部标识误当成说明展示。
 */
export function auditResultLabel(
  entry: Pick<AuditLogEntry, 'action' | 'detail'>,
): string {
  if (entry.action === 'auth.login_succeeded') return '已通过密码验证'
  if (entry.action === 'auth.login_failed') {
    return entry.detail?.reason === 'invalid_credentials'
      ? '邮箱或密码未通过验证'
      : '登录未完成'
  }
  return '系统已记录'
}

export function auditTone(action: string): 'success' | 'failed' | 'neutral' {
  if (action === 'auth.login_succeeded') return 'success'
  if (action === 'auth.login_failed') return 'failed'
  return 'neutral'
}

export function formatAuditTime(iso: string): string {
  const date = new Date(iso)
  if (Number.isNaN(date.getTime())) return iso
  return new Intl.DateTimeFormat('zh-CN', {
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(date)
}
