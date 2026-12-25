import { get, put } from './http'
import type { PageResult } from './http'

export interface DashboardStats {
  userCount: number
  todayNewUsers: number
  pendingMaterials: number
  pendingComments: number
  pendingCompetitionApplications: number
  pendingNotices: number
  pendingPlatforms: number
  pendingFeedback: number
  pendingHoles: number
  pendingHoleComments: number
  totalMaterials: number
  totalHoles: number
  totalNotices: number
  totalFeedback: number
}

export interface AdminUserView {
  id: number
  studentNo?: string
  nickname?: string
  realName?: string
  college?: string
  major?: string
  status: string
  mutedUntil?: string
  lastLoginAt?: string
  createdAt?: string
  roles: string[]
}

export interface OperationLogView {
  id: number
  operatorId?: number
  operatorName?: string
  action: string
  targetType?: string
  targetId?: string
  detail?: string
  ip?: string
  createdAt: string
}

export function fetchDashboard(): Promise<DashboardStats> {
  return get<DashboardStats>('/admin/dashboard')
}

export function fetchAdminUsers(params: { keyword?: string; status?: string; page?: number; size?: number } = {}): Promise<PageResult<AdminUserView>> {
  return get<PageResult<AdminUserView>>('/admin/users', { params })
}

export function updateUserStatus(id: number, status: 'ACTIVE' | 'DISABLED'): Promise<AdminUserView> {
  return put<AdminUserView>(`/admin/users/${id}/status`, { status })
}

export function updateUserRoles(id: number, roles: string[]): Promise<AdminUserView> {
  return put<AdminUserView>(`/admin/users/${id}/roles`, { roles })
}

export function resetUserNickname(id: number, nickname: string): Promise<AdminUserView> {
  return put<AdminUserView>(`/admin/users/${id}/nickname`, { nickname })
}

export function fetchOperationLogs(params: { operatorId?: number; page?: number; size?: number } = {}): Promise<PageResult<OperationLogView>> {
  return get<PageResult<OperationLogView>>('/admin/operation-logs', { params })
}
