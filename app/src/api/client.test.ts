import { describe, expect, it } from 'vitest'
import { ApiError } from './client'

describe('ApiError', () => {
  it('shows message, code and request id', () => {
    const error = new ApiError('书名不能为空', 'EB-40001', 400, 'req-123')
    expect(error.display).toBe('书名不能为空 （EB-40001） 请求号 req-123')
  })

  it('omits empty parts', () => {
    const error = new ApiError('网络不可用', '', 0, '')
    expect(error.display).toBe('网络不可用')
  })
})
