import { del, get, post, put } from './http'
import type { PageResult } from './http'
import type {
  CommentView,
  CourseView,
  FeedbackView,
  MaterialSummary,
  PaidResourceView,
  SensitiveWord,
} from './library'

export interface CoursePayload {
  name: string
  teacher?: string
  year: number
  description?: string
  status?: 'ACTIVE' | 'HIDDEN'
}

// ---------- 课程管理 ----------

export function fetchAdminCourses(): Promise<CourseView[]> {
  return get<CourseView[]>('/admin/courses')
}

export function createCourse(payload: CoursePayload): Promise<unknown> {
  return post<unknown>('/admin/courses', payload)
}

export function updateCourse(id: number, payload: CoursePayload): Promise<unknown> {
  return put<unknown>(`/admin/courses/${id}`, payload)
}

export function deleteCourse(id: number): Promise<void> {
  return del<void>(`/admin/courses/${id}`)
}

export function uploadCourseTextbookImage(courseId: number, image: File, name?: string): Promise<CourseView> {
  const form = new FormData()
  form.append('image', image, image.name)
  if (name && name.trim()) {
    form.append('name', name.trim())
  }
  return post<CourseView>(`/admin/courses/${courseId}/textbook-images`, form)
}

export function deleteCourseTextbookImage(courseId: number, fileId: number): Promise<CourseView> {
  return del<CourseView>(`/admin/courses/${courseId}/textbook-images/${fileId}`)
}

// ---------- 资料审核 ----------

export interface AdminMaterialQuery {
  status?: string
  category?: string
  keyword?: string
  page?: number
  size?: number
}

export function fetchAdminMaterials(query: AdminMaterialQuery = {}): Promise<PageResult<MaterialSummary>> {
  return get<PageResult<MaterialSummary>>('/admin/materials', { params: query })
}

export function approveMaterial(id: number): Promise<unknown> {
  return post<unknown>(`/admin/materials/${id}/approve`)
}

export function rejectMaterial(id: number, remark?: string): Promise<unknown> {
  return post<unknown>(`/admin/materials/${id}/reject`, { remark })
}

export function hideMaterial(id: number): Promise<unknown> {
  return post<unknown>(`/admin/materials/${id}/hide`)
}

export function restoreMaterial(id: number): Promise<unknown> {
  return post<unknown>(`/admin/materials/${id}/restore`)
}

// ---------- 评论审核 ----------

export function fetchAdminComments(status?: string): Promise<CommentView[]> {
  return get<CommentView[]>('/admin/comments', { params: status ? { status } : {} })
}

export function approveComment(id: number): Promise<void> {
  return post<void>(`/admin/comments/${id}/approve`)
}

export function rejectComment(id: number): Promise<void> {
  return post<void>(`/admin/comments/${id}/reject`)
}

export function hideComment(id: number): Promise<void> {
  return post<void>(`/admin/comments/${id}/hide`)
}

// ---------- 敏感词 ----------

export function fetchSensitiveWords(): Promise<SensitiveWord[]> {
  return get<SensitiveWord[]>('/admin/sensitive-words')
}

export function addSensitiveWord(word: string, category?: string): Promise<SensitiveWord> {
  return post<SensitiveWord>('/admin/sensitive-words', { word, category })
}

export function deleteSensitiveWord(id: number): Promise<void> {
  return del<void>(`/admin/sensitive-words/${id}`)
}

// ---------- 反馈处理 ----------

export function fetchAdminFeedback(params: { status?: string; type?: string } = {}): Promise<FeedbackView[]> {
  return get<FeedbackView[]>('/admin/feedback', { params })
}

export function handleFeedback(id: number, status: string, reply?: string): Promise<FeedbackView> {
  return post<FeedbackView>(`/admin/feedback/${id}/handle`, { status, reply })
}

// ---------- 开源资料抓取来源 ----------

export interface ResourceSourceView {
  id: number
  name: string
  sourceType: 'GITHUB_REPO' | 'GITHUB_SEARCH' | 'URL'
  target: string
  license?: string
  enabled: number
  autoApprove: number
  maxItems: number
  lastSyncAt?: string
  lastResult?: string
  createdAt?: string
  updatedAt?: string
}

export interface ResourceSourcePayload {
  name: string
  sourceType: 'GITHUB_REPO' | 'GITHUB_SEARCH' | 'URL'
  target: string
  license?: string
  enabled: boolean
  autoApprove: boolean
  maxItems: number
}

export interface CrawlResult {
  sources: number
  created: number
  skipped: number
  failed: number
  details: string[]
}

export function fetchResourceSources(): Promise<ResourceSourceView[]> {
  return get<ResourceSourceView[]>('/admin/resource-sources')
}

export function createResourceSource(payload: ResourceSourcePayload): Promise<ResourceSourceView> {
  return post<ResourceSourceView>('/admin/resource-sources', payload)
}

export function updateResourceSource(id: number, payload: ResourceSourcePayload): Promise<ResourceSourceView> {
  return put<ResourceSourceView>(`/admin/resource-sources/${id}`, payload)
}

export function deleteResourceSource(id: number): Promise<void> {
  return del<void>(`/admin/resource-sources/${id}`)
}

export function crawlAllSources(): Promise<CrawlResult> {
  return post<CrawlResult>('/admin/resource-sources/crawl')
}

export function crawlSource(id: number): Promise<CrawlResult> {
  return post<CrawlResult>(`/admin/resource-sources/${id}/crawl`)
}

// ---------- 正版/付费资源管理 ----------

export interface PaidResourcePayload {
  name: string
  vendor?: string
  description?: string
  officialUrl: string
  credentialType: 'LINK_ONLY' | 'PERSONAL_TOKEN'
  verifyUrl?: string
  requiresAccount: boolean
  sortOrder?: number
  status?: 'APPROVED' | 'HIDDEN'
}

export function fetchAdminPaidResources(): Promise<PaidResourceView[]> {
  return get<PaidResourceView[]>('/admin/paid-resources')
}

export function createPaidResource(payload: PaidResourcePayload): Promise<PaidResourceView> {
  return post<PaidResourceView>('/admin/paid-resources', payload)
}

export function updatePaidResource(id: number, payload: PaidResourcePayload): Promise<PaidResourceView> {
  return put<PaidResourceView>(`/admin/paid-resources/${id}`, payload)
}

export function deletePaidResource(id: number): Promise<void> {
  return del<void>(`/admin/paid-resources/${id}`)
}
