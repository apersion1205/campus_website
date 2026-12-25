import { del, get, post } from './http'
import type { PageResult } from './http'

export interface HolePostItem {
  id: number
  anonAlias: string
  content: string
  images: string[]
  likeCount: number
  commentCount: number
  liked: boolean
  mine: boolean
  status: string
  sensitiveHit: boolean
  createdAt: string
}

export interface HoleCommentItem {
  id: number
  postId: number
  anonAlias: string
  content: string
  parentId?: number
  replyToAlias?: string
  status: string
  mine: boolean
  createdAt: string
}

export interface HoleDetail {
  post: HolePostItem
  comments: HoleCommentItem[]
}

export interface HoleLikeResult {
  liked: boolean
  likeCount: number
}

export function fetchHoles(params: { sort?: string; page?: number; size?: number } = {}): Promise<PageResult<HolePostItem>> {
  return get<PageResult<HolePostItem>>('/public/holes', { params })
}

export function fetchHoleDetail(id: number): Promise<HoleDetail> {
  return get<HoleDetail>(`/public/holes/${id}`)
}

export function createHole(content: string, images: File[] = []): Promise<HolePostItem> {
  const form = new FormData()
  form.append('content', content)
  images.forEach((image) => form.append('images', image))
  return post<HolePostItem>('/holes', form)
}

export function deleteHole(id: number): Promise<void> {
  return del<void>(`/holes/${id}`)
}

export function toggleHoleLike(id: number): Promise<HoleLikeResult> {
  return post<HoleLikeResult>(`/holes/${id}/like`)
}

export function addHoleComment(id: number, content: string, parentId?: number): Promise<HoleCommentItem> {
  return post<HoleCommentItem>(`/holes/${id}/comments`, { content, parentId })
}

export function deleteHoleComment(id: number): Promise<void> {
  return del<void>(`/holes/comments/${id}`)
}
