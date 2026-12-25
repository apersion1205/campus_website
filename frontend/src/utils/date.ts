function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/** 本地日期格式化为 yyyy-MM-dd */
export function toDateString(date: Date): string {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}`
}

export interface MonthCell {
  date: string
  day: number
  inMonth: boolean
  isToday: boolean
}

/**
 * 生成某月（month 为 1-12）的 42 格月历（周一起始）。
 */
export function monthGrid(year: number, month: number, today: Date = new Date()): MonthCell[] {
  const first = new Date(year, month - 1, 1)
  const offset = (first.getDay() + 6) % 7 // 周一=0 ... 周日=6
  const start = new Date(year, month - 1, 1 - offset)
  const todayStr = toDateString(today)
  const cells: MonthCell[] = []
  for (let i = 0; i < 42; i++) {
    const d = new Date(start.getFullYear(), start.getMonth(), start.getDate() + i)
    const date = toDateString(d)
    cells.push({
      date,
      day: d.getDate(),
      inMonth: d.getMonth() === month - 1,
      isToday: date === todayStr,
    })
  }
  return cells
}

/** 某月首日 00:00:00 与末日 23:59:59 的查询区间（后端 yyyy-MM-dd HH:mm:ss 格式） */
export function monthQueryRange(year: number, month: number): { start: string; end: string } {
  const lastDay = new Date(year, month, 0).getDate()
  return {
    start: `${year}-${pad(month)}-01 00:00:00`,
    end: `${year}-${pad(month)}-${pad(lastDay)} 23:59:59`,
  }
}

/** 取日期字符串中的日（yyyy-MM-dd -> dd） */
export function dayOf(dateStr: string): string {
  return dateStr.slice(8, 10)
}

/** 取时间字符串中的 HH:mm */
export function hmOf(dateTimeStr: string): string {
  const m = dateTimeStr.match(/(\d{2}):(\d{2})/)
  return m ? `${m[1]}:${m[2]}` : ''
}

/** 比较两个 yyyy-MM-dd HH:mm:ss 字符串（同格式可直接字典序比较） */
export function minTime(a: string, b: string): string {
  return a <= b ? a : b
}

export function maxTime(a: string, b: string): string {
  return a >= b ? a : b
}

/** 展开闭区间日期列表（yyyy-MM-dd），用于校历批量维护；非法或倒序返回空数组 */
export function expandDateRange(start: string, end: string): string[] {
  const from = new Date(`${start}T00:00:00`)
  const to = new Date(`${end}T00:00:00`)
  if (Number.isNaN(from.getTime()) || Number.isNaN(to.getTime()) || from > to) {
    return []
  }
  const result: string[] = []
  const cursor = new Date(from.getFullYear(), from.getMonth(), from.getDate())
  while (cursor <= to) {
    result.push(toDateString(cursor))
    cursor.setDate(cursor.getDate() + 1)
  }
  return result
}
