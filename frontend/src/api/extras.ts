import { get, post } from './http'
import type { PageResult } from './http'

export const NOTICE_CATEGORY_LABEL: Record<string, string> = {
  SCHOOL: '全校',
  JWC: '教务处·通知公告',
  JWC_NEWS: '教务处·教务快讯',
  COLLEGE: '学院',
  OTHER: '其他',
}

export interface Platform {
  id: number
  name: string
  description?: string
  url: string
  iconUrl?: string
  status?: string
  createdAt?: string
}

export interface NoticeItem {
  id: number
  sourceId?: number
  category: string
  title: string
  publishTime?: string
  originalUrl?: string
  contentHtml?: string
  attachments?: string
  origin?: string
  status?: string
  createdAt?: string
}

export interface NoticeAttachment {
  name: string
  url: string
}

export interface NoticeSource {
  id: number
  name: string
  category: string
  listUrl: string
  enabled: number
  lastCrawlAt?: string
}

export function fetchPlatforms(): Promise<Platform[]> {
  return get<Platform[]>('/public/platforms')
}

export function applyPlatform(payload: { name: string; description?: string; url: string }): Promise<Platform> {
  return post<Platform>('/platforms/applications', payload)
}

export function fetchNotices(params: { category?: string; page?: number; size?: number } = {}): Promise<PageResult<NoticeItem>> {
  return get<PageResult<NoticeItem>>('/public/notices', { params })
}

export function fetchNoticeDetail(id: number): Promise<NoticeItem> {
  return get<NoticeItem>(`/public/notices/${id}`)
}

export function parseAttachments(notice: NoticeItem | null | undefined): NoticeAttachment[] {
  if (!notice?.attachments) return []
  try {
    const parsed = JSON.parse(notice.attachments)
    return Array.isArray(parsed) ? (parsed as NoticeAttachment[]) : []
  } catch {
    return []
  }
}
