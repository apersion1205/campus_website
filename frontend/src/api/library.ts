import { del, get, post, put } from './http'
import type { PageResult } from './http'

export type MaterialCategory = 'COURSE' | 'RESOURCE'
export type MaterialStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'HIDDEN'

export interface CourseView {
  id: number
  name: string
  teacher?: string
  year: number
  description?: string
  status?: string
  materialCount: number
}

export interface AttachmentView {
  fileId: number
  fileName: string
  size: number
  mime?: string
}

export interface MaterialSummary {
  id: number
  title: string
  category: MaterialCategory
  courseId?: number
  courseName?: string
  uploaderId: number
  uploaderNickname: string
  status: MaterialStatus
  reviewRemark?: string
  ratingAvg: number
  ratingCount: number
  commentCount: number
  attachmentCount: number
  viewCount: number
  createdAt: string
  updatedAt: string
}

export interface CommentView {
  id: number
  userId: number
  nickname: string
  parentId?: number
  content: string
  status: string
  sensitiveHit: number
  createdAt: string
}

export interface MaterialDetail {
  id: number
  title: string
  contentMd?: string
  category: MaterialCategory
  courseId?: number
  courseName?: string
  uploaderId: number
  uploaderNickname: string
  status: MaterialStatus
  ratingAvg: number
  ratingCount: number
  commentCount: number
  viewCount: number
  myRating?: number
  attachments: AttachmentView[]
  comments: CommentView[]
  createdAt: string
  updatedAt: string
}

export interface CourseDetail {
  course: CourseView
  materials: MaterialSummary[]
}

export interface FeedbackView {
  id: number
  userId?: number
  submitterNickname: string
  type: string
  title: string
  content: string
  targetType?: string
  targetId?: number
  contact?: string
  status: string
  adminReply?: string
  handledAt?: string
  createdAt: string
}

export interface SensitiveWord {
  id: number
  word: string
  category?: string
  enabled: number
}

export interface FeedbackPayload {
  type: string
  title: string
  content: string
  targetType?: string
  targetId?: number
  contact?: string
}

// ---------- 公共 ----------

export function fetchCourses(params: { keyword?: string; teacher?: string; year?: number } = {}): Promise<CourseView[]> {
  return get<CourseView[]>('/public/courses', { params })
}

export function fetchCourseDetail(id: number, sort = 'latest'): Promise<CourseDetail> {
  return get<CourseDetail>(`/public/courses/${id}`, { params: { sort } })
}

export interface MaterialQuery {
  category?: MaterialCategory
  courseId?: number
  keyword?: string
  sort?: 'latest' | 'rating'
  page?: number
  size?: number
}

export function fetchMaterials(query: MaterialQuery = {}): Promise<PageResult<MaterialSummary>> {
  return get<PageResult<MaterialSummary>>('/public/materials', { params: query })
}

export function fetchMaterialDetail(id: number): Promise<MaterialDetail> {
  return get<MaterialDetail>(`/public/materials/${id}`)
}

export function submitFeedback(payload: FeedbackPayload): Promise<FeedbackView> {
  return post<FeedbackView>('/public/feedback', payload)
}

export function fileDownloadUrl(fileId: number): string {
  return `/api/v1/public/files/${fileId}/download`
}

// ---------- 用户 ----------

export function uploadMaterial(form: FormData): Promise<MaterialSummary> {
  return post<MaterialSummary>('/materials', form, { headers: { 'Content-Type': 'multipart/form-data' } })
}

export function fetchMyMaterials(): Promise<MaterialSummary[]> {
  return get<MaterialSummary[]>('/materials/mine')
}

export function updateMyMaterial(id: number, payload: { title: string; contentMd?: string }): Promise<unknown> {
  return put<unknown>(`/materials/${id}`, payload)
}

export function deleteMyMaterial(id: number): Promise<void> {
  return del<void>(`/materials/${id}`)
}

export function rateMaterial(id: number, score: number): Promise<void> {
  return post<void>(`/materials/${id}/rating`, { score })
}

export function addComment(id: number, content: string, parentId?: number): Promise<void> {
  return post<void>(`/materials/${id}/comments`, { content, parentId })
}

export function fetchMyFeedback(): Promise<FeedbackView[]> {
  return get<FeedbackView[]>('/feedback/mine')
}
