import { del, get, post, put } from './http'
import type { PageResult } from './http'

export type MaterialCategory = 'COURSE' | 'RESOURCE'
export type MaterialStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'HIDDEN'

export interface TextbookImageView {
  fileId: number
  name?: string
}

export interface CourseView {
  id: number
  name: string
  teacher?: string
  year: number
  description?: string
  status?: string
  materialCount: number
  textbookImages?: TextbookImageView[]
}

/** 图片内联查看地址（教材照、头像等） */
export function fileViewUrl(fileId: number): string {
  return `/api/v1/public/files/${fileId}/view`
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
  origin?: 'USER' | 'CRAWLER'
  sourceUrl?: string
  sourceName?: string
  license?: string
  createdAt: string
  updatedAt: string
  likeCount?: number
}

export interface CommentView {
  id: number
  userId: number
  nickname: string
  avatarUrl?: string
  parentId?: number
  replyToUserId?: number
  replyToNickname?: string
  content: string
  status: string
  sensitiveHit: number
  likeCount?: number
  liked?: boolean
  mine?: boolean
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
  origin?: 'USER' | 'CRAWLER'
  sourceUrl?: string
  sourceName?: string
  license?: string
  createdAt: string
  updatedAt: string
  likeCount?: number
  liked?: boolean
}

export interface RatingResult {
  myRating: number
  ratingAvg: number
  ratingCount: number
}

export interface LikeResult {
  liked: boolean
  likeCount: number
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

export function rateMaterial(id: number, score: number): Promise<RatingResult> {
  return post<RatingResult>(`/materials/${id}/rating`, { score })
}

export function toggleMaterialLike(id: number): Promise<LikeResult> {
  return post<LikeResult>(`/materials/${id}/like`)
}

export function addComment(id: number, content: string, parentId?: number): Promise<CommentView> {
  return post<CommentView>(`/materials/${id}/comments`, { content, parentId })
}

export function toggleCommentLike(commentId: number): Promise<LikeResult> {
  return post<LikeResult>(`/materials/comments/${commentId}/like`)
}

export function deleteMaterialComment(commentId: number): Promise<void> {
  return del<void>(`/materials/comments/${commentId}`)
}

export function fetchMyFeedback(): Promise<FeedbackView[]> {
  return get<FeedbackView[]>('/feedback/mine')
}

// ---------- 正版/付费资源 ----------

export interface PaidResourceView {
  id: number
  name: string
  vendor?: string
  description?: string
  officialUrl: string
  credentialType: 'LINK_ONLY' | 'PERSONAL_TOKEN'
  verifyUrl?: string
  requiresAccount: boolean
  sortOrder?: number
  status?: string
}

export interface CredentialStatus {
  resourceId: number
  linkOnly: boolean
  bound: boolean
  verified: boolean
  hint?: string
  verifiedAt?: string
}

export interface PaidAccessView {
  resourceId: number
  name: string
  downloadUrl: string
  credentialType: string
  verified: boolean
  message?: string
}

export function fetchPaidResources(): Promise<PaidResourceView[]> {
  return get<PaidResourceView[]>('/public/paid-resources')
}

export function fetchCredentialStatus(resourceId: number): Promise<CredentialStatus> {
  return get<CredentialStatus>(`/paid-resources/${resourceId}/credential`)
}

export function bindCredential(resourceId: number, credential: string): Promise<CredentialStatus> {
  return post<CredentialStatus>(`/paid-resources/${resourceId}/credential`, { credential })
}

export function unbindCredential(resourceId: number): Promise<void> {
  return del<void>(`/paid-resources/${resourceId}/credential`)
}

export function requestPaidAccess(resourceId: number): Promise<PaidAccessView> {
  return post<PaidAccessView>(`/paid-resources/${resourceId}/access`)
}
