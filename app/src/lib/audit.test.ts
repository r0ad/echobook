import { describe, expect, it } from 'vitest'
import { auditActionLabel, auditResultLabel, auditTone, formatAuditTime } from './audit'

describe('audit log presentation', () => {
  it('translates known login events and never exposes raw backend actions', () => {
    expect(auditActionLabel('auth.login_succeeded')).toBe('登录成功')
    expect(auditActionLabel('auth.login_failed')).toBe('登录失败')
    expect(auditActionLabel('future.event')).toBe('其他安全事件')
  })

  it('explains only allow-listed, user-readable results', () => {
    expect(
      auditResultLabel({ action: 'auth.login_succeeded', detail: { internal: 'secret' } }),
    ).toBe('已通过密码验证')
    expect(
      auditResultLabel({
        action: 'auth.login_failed',
        detail: { reason: 'invalid_credentials', account: 'private@example.com' },
      }),
    ).toBe('邮箱或密码未通过验证')
    expect(
      auditResultLabel({ action: 'auth.login_failed', detail: { reason: 'unexpected' } }),
    ).toBe('登录未完成')
    expect(auditResultLabel({ action: 'future.event', detail: {} })).toBe('系统已记录')
  })

  it('uses a neutral tone for unknown events and a failed tone for failed logins', () => {
    expect(auditTone('auth.login_succeeded')).toBe('success')
    expect(auditTone('auth.login_failed')).toBe('failed')
    expect(auditTone('future.event')).toBe('neutral')
  })

  it('formats valid timestamps and leaves an invalid one visible', () => {
    expect(formatAuditTime('2026-12-16T07:30:00Z')).toContain('2026')
    expect(formatAuditTime('not-a-date')).toBe('not-a-date')
  })
})
