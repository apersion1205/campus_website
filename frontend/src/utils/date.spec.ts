import { describe, expect, it } from 'vitest'

import { expandDateRange, hmOf, monthGrid, monthQueryRange, toDateString } from './date'

describe('date utils', () => {
  it('formats local date as yyyy-MM-dd', () => {
    expect(toDateString(new Date(2026, 0, 5))).toBe('2026-01-05')
  })

  it('builds a 42-cell month grid starting on Monday', () => {
    // 2026-12-01 是周二，因此第一格应为 2026-11-30（周一）
    const cells = monthGrid(2026, 12, new Date(2026, 11, 26))
    expect(cells).toHaveLength(42)
    expect(cells[0].date).toBe('2026-11-30')
    expect(cells[0].inMonth).toBe(false)
    expect(cells[1].date).toBe('2026-12-01')
    expect(cells[1].inMonth).toBe(true)
    expect(cells.find((c) => c.date === '2026-12-26')?.isToday).toBe(true)
    expect(cells.some((c) => c.date === '2026-12-31' && c.inMonth)).toBe(true)
  })

  it('returns inclusive month query range', () => {
    expect(monthQueryRange(2027, 2)).toEqual({
      start: '2027-02-01 00:00:00',
      end: '2027-02-28 23:59:59',
    })
  })

  it('extracts hour and minute from datetime string', () => {
    expect(hmOf('2026-12-28 09:05:00')).toBe('09:05')
  })

  it('expands an inclusive date range', () => {
    expect(expandDateRange('2027-01-01', '2027-01-03')).toEqual(['2027-01-01', '2027-01-02', '2027-01-03'])
    expect(expandDateRange('2027-01-03', '2027-01-01')).toEqual([])
  })
})
