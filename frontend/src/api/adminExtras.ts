import { del, get, post, put } from './http'
import type { PageResult } from './http'
import type { NoticeItem, NoticeSource, Platform } from './extras'

export interface NoticePayload {
  title: string
  category: string
  publishTime?: string
  contentHtml?: string
  attachments?: string
}

export interface NoticeSourcePayload {
  name: string
  category: string
  listUrl: string
  enabled?: boolean
}

export function fetchAdminPlatforms(status?: string): Promise<Platform[]> {
  return get<Platform[]>('/admin/platforms', { params: status ? { status } : {} })
}

export function approvePlatform(id: number): Promise<Platform> {
  return post<Platform>(`/admin/platforms/${id}/approve`)
}

export function rejectPlatform(id: number): Promise<Platform> {
  return post<Platform>(`/admin/platforms/${id}/reject`)
}

export function hidePlatform(id: number): Promise<Platform> {
  return post<Platform>(`/admin/platforms/${id}/hide`)
}

export function fetchAdminNotices(params: { status?: string; category?: string; keyword?: string; page?: number; size?: number } = {}): Promise<PageResult<NoticeItem>> {
  return get<PageResult<NoticeItem>>('/admin/notices', { params })
}

export function createNotice(payload: NoticePayload): Promise<NoticeItem> {
  return post<NoticeItem>('/admin/notices', payload)
}

export function updateNotice(id: number, payload: NoticePayload): Promise<NoticeItem> {
  return put<NoticeItem>(`/admin/notices/${id}`, payload)
}

export function deleteNotice(id: number): Promise<void> {
  return del<void>(`/admin/notices/${id}`)
}

export function approveNotice(id: number): Promise<NoticeItem> {
  return post<NoticeItem>(`/admin/notices/${id}/approve`)
}

export function ignoreNotice(id: number): Promise<NoticeItem> {
  return post<NoticeItem>(`/admin/notices/${id}/ignore`)
}

export function hideNotice(id: number): Promise<NoticeItem> {
  return post<NoticeItem>(`/admin/notices/${id}/hide`)
}

export function crawlNotices(): Promise<{ added: number }> {
  return post<{ added: number }>('/admin/notices/crawl')
}

export function fetchNoticeSources(): Promise<NoticeSource[]> {
  return get<NoticeSource[]>('/admin/notice-sources')
}

export function createNoticeSource(payload: NoticeSourcePayload): Promise<NoticeSource> {
  return post<NoticeSource>('/admin/notice-sources', payload)
}

export function updateNoticeSource(id: number, payload: NoticeSourcePayload): Promise<NoticeSource> {
  return put<NoticeSource>(`/admin/notice-sources/${id}`, payload)
}

export function deleteNoticeSource(id: number): Promise<void> {
  return del<void>(`/admin/notice-sources/${id}`)
}
