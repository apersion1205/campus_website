import { get, post, put, del } from './http'

export interface SchoolCalendarItem {
  id: number
  date: string
  dayType: 'HOLIDAY' | 'WORKDAY'
  name?: string
  remark?: string
}

export interface CompetitionType {
  id: number
  name: string
  color?: string
  sortOrder: number
  enabled: number
}

export interface CompetitionView {
  id: number
  title: string
  typeId: number
  typeName: string
  typeColor?: string
  description?: string
  startTime: string
  endTime: string
  location?: string
  registerUrl?: string
  source: 'ADMIN' | 'USER'
  status: string
}

export interface CompetitionApplication {
  id: number
  title: string
  typeId: number
  typeName: string
  typeColor?: string
  description?: string
  startTime: string
  endTime: string
  location?: string
  registerUrl?: string
  applicantId: number
  applicantNickname?: string
  status: 'PENDING' | 'APPROVED' | 'REJECTED'
  reviewRemark?: string
  reviewedAt?: string
  competitionId?: number
  createdAt: string
}

export type EventType = 'EXAM' | 'MAKEUP' | 'CUSTOM'

export interface EventView {
  id: number
  title: string
  eventType: EventType
  startTime: string
  endTime: string
  location?: string
  remark?: string
  source: 'MANUAL' | 'JW_IMPORT'
  jwEventId?: string
}

export interface EventPayload {
  title: string
  eventType: EventType
  startTime: string
  endTime: string
  location?: string
  remark?: string
}

export type AssessmentType = 'EXAM' | 'ASSESS' | 'OTHER' | 'UNDECIDED'

export interface CourseView {
  id: number
  name: string
  teacher?: string
  location?: string
  weekday: number
  startSection: number
  endSection: number
  startWeek: number
  endWeek: number
  weekType: 'ALL' | 'ODD' | 'EVEN'
  credit?: number
  assessmentType: AssessmentType
  hours?: number
  source: 'MANUAL' | 'JW_IMPORT'
  jwCourseId?: string
}

export type CoursePayload = Omit<CourseView, 'id' | 'source' | 'jwCourseId'>

export interface CompetitionPayload {
  title: string
  typeId: number
  description?: string
  startTime: string
  endTime: string
  location?: string
  registerUrl?: string
}

export interface ApiParams {
  [key: string]: string | number | undefined
}

// ---------- 公共接口 ----------

export function fetchSchoolCalendar(start: string, end: string): Promise<SchoolCalendarItem[]> {
  return get<SchoolCalendarItem[]>('/public/calendar/school', { params: { start, end } })
}

export function fetchCompetitionTypes(): Promise<CompetitionType[]> {
  return get<CompetitionType[]>('/public/competition-types')
}

export function fetchCompetitions(params: ApiParams = {}): Promise<CompetitionView[]> {
  return get<CompetitionView[]>('/public/competitions', { params })
}

// ---------- 事务日历 ----------

export function fetchEvents(start: string, end: string): Promise<EventView[]> {
  return get<EventView[]>('/calendar/events', { params: { start, end } })
}

export function fetchUpcoming(limit = 4): Promise<EventView[]> {
  return get<EventView[]>('/calendar/events/upcoming', { params: { limit } })
}

export function createEvent(payload: EventPayload): Promise<EventView> {
  return post<EventView>('/calendar/events', payload)
}

export function updateEvent(id: number, payload: EventPayload): Promise<EventView> {
  return put<EventView>(`/calendar/events/${id}`, payload)
}

export function deleteEvent(id: number): Promise<void> {
  return del<void>(`/calendar/events/${id}`)
}

export function importMockExams(): Promise<number> {
  return post<number>('/calendar/events/import/mock')
}

// ---------- 课程表 ----------

export function fetchCourses(): Promise<CourseView[]> {
  return get<CourseView[]>('/calendar/courses')
}

export function createCourse(payload: CoursePayload): Promise<CourseView> {
  return post<CourseView>('/calendar/courses', payload)
}

export function updateCourse(id: number, payload: CoursePayload): Promise<CourseView> {
  return put<CourseView>(`/calendar/courses/${id}`, payload)
}

export function deleteCourse(id: number): Promise<void> {
  return del<void>(`/calendar/courses/${id}`)
}

export function importMockCourses(): Promise<number> {
  return post<number>('/calendar/courses/import/mock')
}

// ---------- 竞赛申请 ----------

export function submitCompetitionApplication(payload: CompetitionPayload): Promise<void> {
  return post<void>('/competitions/applications', payload)
}

export function fetchMyApplications(): Promise<CompetitionApplication[]> {
  return get<CompetitionApplication[]>('/competitions/applications/mine')
}

// ---------- 管理端（竞赛直接发布） ----------

export function adminCreateCompetition(payload: CompetitionPayload): Promise<void> {
  return post<void>('/admin/competitions', payload)
}
