import { del, get, post } from './http'
import type { PageResult } from './http'
import type { AnnouncementItem } from './messages'

export interface AdminHolePost {
  id: number
  authorId: number
  authorNickname: string
  authorStudentNo?: string
  anonAlias: string
  content: string
  images: string[]
  likeCount: number
  commentCount: number
  status: string
  sensitiveHit: boolean
  createdAt: string
}

export interface AdminHoleComment {
  id: number
  postId: number
  authorId: number
  authorNickname: string
  authorStudentNo?: string
  anonAlias: string
  content: string
  parentId?: number
  status: string
  sensitiveHit: boolean
  createdAt: string
}

export interface MuteResult {
  userId: number
  mutedUntil: string
}

// ---------- 公告群发 ----------

export function fetchAdminAnnouncements(page = 1, size = 10): Promise<PageResult<AnnouncementItem>> {
  return get<PageResult<AnnouncementItem>>('/admin/announcements', { params: { page, size } })
}

export interface AnnouncementPayload {
  title: string
  content: string
  targetCollege?: string
  targetMajor?: string
  important?: boolean
}

export function publishAnnouncement(payload: AnnouncementPayload): Promise<AnnouncementItem> {
  return post<AnnouncementItem>('/admin/announcements', payload)
}

export function deleteAnnouncement(id: number): Promise<void> {
  return del<void>(`/admin/announcements/${id}`)
}

// ---------- 树洞管理 ----------

export function fetchAdminHoles(params: {
  status?: string
  keyword?: string
  sensitiveOnly?: boolean
  page?: number
  size?: number
} = {}): Promise<PageResult<AdminHolePost>> {
  return get<PageResult<AdminHolePost>>('/admin/holes', { params })
}

export function approveHole(id: number): Promise<AdminHolePost> {
  return post<AdminHolePost>(`/admin/holes/${id}/approve`)
}

export function hideHole(id: number): Promise<AdminHolePost> {
  return post<AdminHolePost>(`/admin/holes/${id}/hide`)
}

export function restoreHole(id: number): Promise<AdminHolePost> {
  return post<AdminHolePost>(`/admin/holes/${id}/restore`)
}

export function deleteHoleAsAdmin(id: number): Promise<void> {
  return del<void>(`/admin/holes/${id}`)
}

export function fetchAdminHoleComments(postId: number): Promise<AdminHoleComment[]> {
  return get<AdminHoleComment[]>(`/admin/holes/${postId}/comments`)
}

export function approveHoleComment(id: number): Promise<AdminHoleComment> {
  return post<AdminHoleComment>(`/admin/holes/comments/${id}/approve`)
}

export function hideHoleComment(id: number): Promise<AdminHoleComment> {
  return post<AdminHoleComment>(`/admin/holes/comments/${id}/hide`)
}

export function restoreHoleComment(id: number): Promise<AdminHoleComment> {
  return post<AdminHoleComment>(`/admin/holes/comments/${id}/restore`)
}

export function deleteHoleCommentAsAdmin(id: number): Promise<void> {
  return del<void>(`/admin/holes/comments/${id}`)
}

export function muteUser(userId: number, minutes: number): Promise<MuteResult> {
  return post<MuteResult>(`/admin/users/${userId}/mute`, { minutes })
}

export function unmuteUser(userId: number): Promise<void> {
  return del<void>(`/admin/users/${userId}/mute`)
}
