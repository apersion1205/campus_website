import { describe, expect, it } from 'vitest'

import { sectionEnd, sectionStart, sectionTimeRange } from './sections'

describe('sections.ts 课表节次时间', () => {
  it('返回图片提供的 1-9 节时间', () => {
    expect(sectionStart(1)).toBe('08:30')
    expect(sectionEnd(1)).toBe('09:15')
    expect(sectionStart(5)).toBe('14:00')
    expect(sectionEnd(9)).toBe('19:45')
  })

  it('未知节次返回空字符串', () => {
    expect(sectionStart(10)).toBe('')
    expect(sectionEnd(99)).toBe('')
  })

  it('时间段：起止都已知用连字符', () => {
    expect(sectionTimeRange(1, 4)).toBe('08:30-12:00')
    expect(sectionTimeRange(5, 6)).toBe('14:00-15:35')
  })

  it('时间段：仅开始节次已知显示“起”，均未知返回空', () => {
    expect(sectionTimeRange(9, 10)).toBe('19:00 起')
    expect(sectionTimeRange(10, 11)).toBe('')
  })
})
