import { del, get, post, put } from './http'
import type {
  CompetitionApplication,
  CompetitionPayload,
  CompetitionType,
  CompetitionView,
  SchoolCalendarItem,
} from './calendar'
import type { ServiceCategory, ServiceLink } from './portal'

// ---------- 服务入口管理 ----------

export interface ServiceLinkPayload {
  name: string
  description?: string
  url: string
  iconUrl?: string
  category: ServiceCategory
  sortOrder?: number
  enabled?: boolean
}

export function fetchAdminServices(): Promise<ServiceLink[]> {
  return get<ServiceLink[]>('/admin/services')
}

export function createService(payload: ServiceLinkPayload): Promise<ServiceLink> {
  return post<ServiceLink>('/admin/services', payload)
}

export function updateService(id: number, payload: ServiceLinkPayload): Promise<ServiceLink> {
  return put<ServiceLink>(`/admin/services/${id}`, payload)
}

export function deleteService(id: number): Promise<void> {
  return del<void>(`/admin/services/${id}`)
}

// ---------- 校历管理 ----------

export interface HolidayItem {
  date: string
  dayType: 'HOLIDAY' | 'WORKDAY'
  name?: string
  remark?: string
}

export function fetchAdminHolidays(start: string, end: string): Promise<SchoolCalendarItem[]> {
  return get<SchoolCalendarItem[]>('/admin/calendar/holidays', { params: { start, end } })
}

export function batchHolidays(items: HolidayItem[]): Promise<number> {
  return post<number>('/admin/calendar/holidays/batch', { items })
}

export function deleteHoliday(id: number): Promise<void> {
  return del<void>(`/admin/calendar/holidays/${id}`)
}

// ---------- 竞赛类型管理 ----------

export interface CompetitionTypePayload {
  name: string
  color?: string
  sortOrder?: number
  enabled?: boolean
}

export function fetchAdminTypes(): Promise<CompetitionType[]> {
  return get<CompetitionType[]>('/admin/competition-types')
}

export function createType(payload: CompetitionTypePayload): Promise<CompetitionType> {
  return post<CompetitionType>('/admin/competition-types', payload)
}

export function updateType(id: number, payload: CompetitionTypePayload): Promise<CompetitionType> {
  return put<CompetitionType>(`/admin/competition-types/${id}`, payload)
}

export function deleteType(id: number): Promise<void> {
  return del<void>(`/admin/competition-types/${id}`)
}

// ---------- 竞赛管理 ----------

export function fetchAdminCompetitions(): Promise<CompetitionView[]> {
  return get<CompetitionView[]>('/admin/competitions')
}

export function adminCreateCompetition(payload: CompetitionPayload): Promise<unknown> {
  return post<unknown>('/admin/competitions', payload)
}

export function adminUpdateCompetition(id: number, payload: CompetitionPayload): Promise<unknown> {
  return put<unknown>(`/admin/competitions/${id}`, payload)
}

export function adminDeleteCompetition(id: number): Promise<void> {
  return del<void>(`/admin/competitions/${id}`)
}

// ---------- 竞赛申请审核 ----------

export function fetchAdminApplications(status?: string): Promise<CompetitionApplication[]> {
  return get<CompetitionApplication[]>('/admin/competition-applications', {
    params: status ? { status } : {},
  })
}

export function approveApplication(id: number, remark?: string): Promise<unknown> {
  return post<unknown>(`/admin/competition-applications/${id}/approve`, { remark })
}

export function rejectApplication(id: number, remark?: string): Promise<void> {
  return post<void>(`/admin/competition-applications/${id}/reject`, { remark })
}
