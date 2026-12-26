/**
 * 本校课表节次时间（依据教务课表时间表提供）。
 * 仅录入已知节次 1-9；10 节及以后暂无官方时间，界面按"开始时间 + 起"展示。
 */
export const SECTION_TIMES: Record<number, { start: string; end: string }> = {
  1: { start: '08:30', end: '09:15' },
  2: { start: '09:20', end: '10:05' },
  3: { start: '10:25', end: '11:10' },
  4: { start: '11:15', end: '12:00' },
  5: { start: '14:00', end: '14:45' },
  6: { start: '14:50', end: '15:35' },
  7: { start: '15:55', end: '16:40' },
  8: { start: '16:45', end: '17:30' },
  9: { start: '19:00', end: '19:45' },
}

/** 某节次开始时间，未知返回空字符串 */
export function sectionStart(section: number): string {
  return SECTION_TIMES[section]?.start ?? ''
}

/** 某节次结束时间，未知返回空字符串 */
export function sectionEnd(section: number): string {
  return SECTION_TIMES[section]?.end ?? ''
}

/** 课表时间段文本：起止均已知返回 "08:30-11:10"；仅开始已知返回 "19:00 起"；均未知返回空 */
export function sectionTimeRange(startSection: number, endSection: number): string {
  const start = SECTION_TIMES[startSection]?.start
  const end = SECTION_TIMES[endSection]?.end
  if (start && end) {
    return `${start}-${end}`
  }
  if (start) {
    return `${start} 起`
  }
  return ''
}
