import { del, get, post, put } from './http'

export interface JwTerm {
  xnm: number
  xqm: number
  name: string
}

export interface JwStatus {
  adapter: string
  bound: boolean
  autoSync: boolean
  lastSyncAt?: string
  sessionExpireAt?: string
  currentTerm: JwTerm
}

/** 教务学籍信息（来自正方学生个人信息页面，姓名/学院/专业会自动同步到站内资料） */
export interface JwStudentProfile {
  studentNo?: string
  name?: string
  college?: string
  major?: string
  className?: string
  grade?: string
  gender?: string
  nation?: string
  politicalStatus?: string
}

export interface JwGrade {
  jwId: string
  courseName: string
  credit?: number
  score?: string
  gpa?: string
  termName: string
  courseType?: string
}

export interface JwCourse {
  jwId: string
  name: string
  teacher?: string
  location?: string
  weekday: number
  startSection: number
  endSection: number
  startWeek: number
  endWeek: number
  weekType: string
  credit?: number
  assessmentType?: string
  hours?: number
}

export interface JwExam {
  jwId: string
  title: string
  eventType: string
  startTime: string
  endTime: string
  location?: string
  remark?: string
}

export interface JwImportResult {
  imported: number
}

export interface JwTermParams {
  xnm?: number
  xqm?: number
}

export function fetchJwStatus(): Promise<JwStatus> {
  return get<JwStatus>('/jw/status')
}

export function fetchJwProfile(): Promise<JwStudentProfile | null> {
  return get<JwStudentProfile | null>('/jw/profile')
}

export function bindJwAccount(username: string, password: string): Promise<JwStatus> {
  return post<JwStatus>('/jw/bind', { username: username || undefined, password })
}

export function unbindJwAccount(): Promise<JwStatus> {
  return del<JwStatus>('/jw/bind')
}

export function setJwAutoSync(enabled: boolean): Promise<JwStatus> {
  return put<JwStatus>('/jw/auto-sync', { enabled })
}

export type JwGradeSort = '' | 'score_desc' | 'score_asc'

export function fetchJwGrades(params: JwTermParams & { sort?: JwGradeSort } = {}): Promise<JwGrade[]> {
  const query: Record<string, unknown> = { ...params }
  if (!query.sort) {
    delete query.sort
  }
  return get<JwGrade[]>('/jw/grades', { params: query })
}

export function fetchJwTimetable(params: JwTermParams = {}): Promise<JwCourse[]> {
  return get<JwCourse[]>('/jw/timetable', { params })
}

export function fetchJwExams(params: JwTermParams = {}): Promise<JwExam[]> {
  return get<JwExam[]>('/jw/exams', { params })
}

export function importJwExams(): Promise<JwImportResult> {
  return post<JwImportResult>('/jw/import/exams')
}

export function importJwTimetable(): Promise<JwImportResult> {
  return post<JwImportResult>('/jw/import/timetable')
}
