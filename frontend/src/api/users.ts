import { get } from './http'

export interface PublicMaterialView {
  id: number
  title: string
  category: string
  courseName?: string
  ratingAvg: number
  likeCount: number
  commentCount: number
  updatedAt: string
}

export interface PublicCommentView {
  commentId: number
  materialId: number
  materialTitle: string
  content: string
  createdAt: string
}

export interface PublicProfileView {
  id: number
  nickname: string
  avatarUrl?: string
  signature?: string
  college?: string
  major?: string
  createdAt: string
  materialCount: number
  commentCount: number
  receivedLikes: number
  materials: PublicMaterialView[]
  comments: PublicCommentView[]
}

/** 用户公开主页（仅含可公开信息） */
export function fetchPublicProfile(userId: number): Promise<PublicProfileView> {
  return get<PublicProfileView>(`/users/${userId}/profile`)
}
