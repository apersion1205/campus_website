import { del, get, post, put } from './http'
import type { PageResult } from './http'
import type {
  CommentView,
  CourseView,
  FeedbackView,
  MaterialSummary,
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
