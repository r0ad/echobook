import { describe, expect, it } from 'vitest'
import {
  buildCaptureLink,
  formatInviteExpiry,
  guestCanSubmit,
  guestCharacterCount,
  guestLengthHint,
} from './guestCapture'

describe('免登录讲述轻入口', () => {
  it('按去除首尾空白后的字数给出提示并限制提交', () => {
    expect(guestCharacterCount('  一二三  ')).toBe(3)
    expect(guestLengthHint('')).toContain('至少写 20 个字')
    expect(guestLengthHint('一二三')).toContain('还差 17 个字')
    expect(guestLengthHint('字'.repeat(20))).toContain('已经写了 20 个字')
    expect(guestLengthHint('字'.repeat(5001))).toContain('再精简 1 个字')
    expect(guestCanSubmit('字'.repeat(19))).toBe(false)
    expect(guestCanSubmit('字'.repeat(20))).toBe(true)
    expect(guestCanSubmit('字'.repeat(20), true)).toBe(false)
  })

  it('生成带 hash 路由的完整链接并保留部署子路径', () => {
    expect(buildCaptureLink('abc_123', 'https://echo.example', '/family/')).toBe(
      'https://echo.example/family/#/capture/abc_123',
    )
  })

  it('格式化邀请失效时间，无法解析时给出明确占位', () => {
    expect(formatInviteExpiry('2026-12-16T08:00:00Z')).toContain('12月16日')
    expect(formatInviteExpiry('not-a-date')).toBe('时间未知')
  })
})
