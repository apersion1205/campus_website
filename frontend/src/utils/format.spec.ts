import { describe, expect, it } from 'vitest'

import { formatDateTime, relativeTime } from './format'

describe('formatDateTime', () => {
  it('formats a Date with zero padding', () => {
    expect(formatDateTime(new Date(2026, 0, 5, 8, 3, 9))).toBe('2026-01-05 08:03:09')
  })

  it('returns empty string for invalid input', () => {
    expect(formatDateTime('not-a-date')).toBe('')
  })
})

describe('relativeTime', () => {
  const now = new Date(2026, 11, 25, 12, 0, 0).getTime()

  it('returns 刚刚 within one minute', () => {
    expect(relativeTime(new Date(now - 30 * 1000), now)).toBe('刚刚')
  })

  it('returns minutes for less than an hour', () => {
    expect(relativeTime(new Date(now - 15 * 60 * 1000), now)).toBe('15 分钟前')
  })

  it('returns hours for less than a day', () => {
    expect(relativeTime(new Date(now - 5 * 3600 * 1000), now)).toBe('5 小时前')
  })

  it('returns days within a week', () => {
    expect(relativeTime(new Date(now - 3 * 86400 * 1000), now)).toBe('3 天前')
  })

  it('returns date string beyond a week', () => {
    expect(relativeTime(new Date(2026, 11, 1, 9, 0, 0), now)).toBe('2026-12-01')
  })
})
