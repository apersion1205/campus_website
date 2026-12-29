import http, { del, get, post } from './http'
import type { PageResult } from './http'

export interface UserBrief {
  id: number
  nickname: string
  studentNoMasked?: string
}

export interface MessageAttachment {
  fileId: number
  fileName: string
  size: number
  mime?: string
  image: boolean
}

export interface MessageItem {
  id: number
  conversationId: number
  senderId: number
  receiverId: number
  content: string
  attachments: MessageAttachment[]
  readAt?: string
  createdAt: string
  mine: boolean
}

export interface ConversationItem {
  id: number
  peerId: number
  peerNickname: string
  lastMessagePreview: string
  lastMessageAt?: string
  unreadCount: number
}

export interface UnreadSummary {
  messageUnread: number
  announcementUnread: number
  total: number
}

export interface AnnouncementItem {
  id: number
  title: string
  content?: string
  senderId?: number
  senderNickname?: string
  read: boolean
  readCount?: number
  totalUsers?: number
  createdAt: string
  targetCollege?: string
  targetMajor?: string
  important?: boolean
}

/** WebSocket /user/queue/notify 推送的私信负载 */
export interface NotifyMessage {
  type: 'MESSAGE'
  conversationId: number
  messageId: number
  senderId: number
  senderNickname: string
  preview: string
  unreadCount: number
  announcementUnread: number
}

/** WebSocket /topic/announcement 广播的公告负载 */
export interface NotifyAnnouncement {
  type: 'ANNOUNCEMENT'
  id: number
  title: string
}

export function searchUsers(keyword: string): Promise<UserBrief[]> {
  return get<UserBrief[]>('/users/search', { params: { keyword } })
}

export function fetchConversations(): Promise<ConversationItem[]> {
  return get<ConversationItem[]>('/messages/conversations')
}

export function fetchMessages(conversationId: number, page = 1, size = 50): Promise<PageResult<MessageItem>> {
  return get<PageResult<MessageItem>>(`/messages/conversations/${conversationId}/messages`, { params: { page, size } })
}

export function sendMessage(receiverId: number, content: string, files: File[] = []): Promise<MessageItem> {
  const form = new FormData()
  form.append('receiverId', String(receiverId))
  if (content) form.append('content', content)
  files.forEach((file) => form.append('files', file))
  return post<MessageItem>('/messages', form)
}

export function markConversationRead(conversationId: number): Promise<void> {
  return post<void>(`/messages/conversations/${conversationId}/read`)
}

export function hideConversation(conversationId: number): Promise<void> {
  return del<void>(`/messages/conversations/${conversationId}`)
}

export function fetchUnread(): Promise<UnreadSummary> {
  return get<UnreadSummary>('/messages/unread')
}

/** 私信附件需要携带 Authorization 头下载，因此先取 blob 再触发浏览器下载 */
export async function downloadMessageAttachment(fileId: number, fileName: string): Promise<void> {
  const response = await http.get(`/messages/files/${fileId}/download`, { responseType: 'blob' })
  const url = URL.createObjectURL(response.data as Blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = fileName
  document.body.appendChild(anchor)
  anchor.click()
  anchor.remove()
  setTimeout(() => URL.revokeObjectURL(url), 1000)
}

export function fetchAnnouncements(page = 1, size = 10): Promise<PageResult<AnnouncementItem>> {
  return get<PageResult<AnnouncementItem>>('/announcements', { params: { page, size } })
}

export function fetchAnnouncementDetail(id: number): Promise<AnnouncementItem> {
  return get<AnnouncementItem>(`/announcements/${id}`)
}

export function markAnnouncementRead(id: number): Promise<void> {
  return post<void>(`/announcements/${id}/read`)
}

/** 当前用户未读的重要公告（登录后强制弹窗提醒） */
export function fetchImportantUnreadAnnouncements(): Promise<AnnouncementItem[]> {
  return get<AnnouncementItem[]>('/announcements/important-unread')
}
