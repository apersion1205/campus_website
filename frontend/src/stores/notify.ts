import { ref } from 'vue'
import { defineStore } from 'pinia'
import { Client, type IMessage } from '@stomp/stompjs'
import { ElNotification } from 'element-plus'

import { getAccessToken } from '@/api/http'
import { fetchUnread, type NotifyAnnouncement, type NotifyMessage } from '@/api/messages'

type MessageListener = (payload: NotifyMessage) => void
type AnnouncementListener = (payload: NotifyAnnouncement) => void

/**
 * 站内信实时通知：通过 STOMP over WebSocket 订阅 /user/queue/notify 与 /topic/announcement，
 * 维护未读数并通知页面组件。
 */
export const useNotifyStore = defineStore('notify', () => {
  const messageUnread = ref(0)
  const announcementUnread = ref(0)
  const connected = ref(false)

  let client: Client | null = null
  const messageListeners = new Set<MessageListener>()
  const announcementListeners = new Set<AnnouncementListener>()

  function setUnread(message: number, announcement: number): void {
    messageUnread.value = Math.max(0, message)
    announcementUnread.value = Math.max(0, announcement)
  }

  async function refreshUnread(): Promise<void> {
    if (!getAccessToken()) {
      setUnread(0, 0)
      return
    }
    try {
      const data = await fetchUnread()
      setUnread(data.messageUnread, data.announcementUnread)
    } catch {
      // 未读数获取失败不影响页面
    }
  }

  function handleMessage(frame: IMessage): void {
    try {
      const payload = JSON.parse(frame.body) as NotifyMessage | NotifyAnnouncement
      if (payload?.type === 'ANNOUNCEMENT') {
        handleAnnouncementPayload(payload as NotifyAnnouncement)
        return
      }
      const msg = payload as NotifyMessage
      setUnread(msg.unreadCount, msg.announcementUnread)
      messageListeners.forEach((listener) => listener(msg))
      ElNotification({
        title: `新消息 · ${msg.senderNickname}`,
        message: msg.preview,
        position: 'bottom-right',
        duration: 4000,
      })
    } catch {
      // 忽略无法解析的帧
    }
  }

  function handleAnnouncement(frame: IMessage): void {
    try {
      handleAnnouncementPayload(JSON.parse(frame.body) as NotifyAnnouncement)
    } catch {
      // 忽略无法解析的帧
    }
  }

  function handleAnnouncementPayload(payload: NotifyAnnouncement): void {
    announcementUnread.value += 1
    announcementListeners.forEach((listener) => listener(payload))
    ElNotification({
      title: '新公告',
      message: payload.title,
      type: 'info',
      position: 'bottom-right',
      duration: 5000,
    })
  }

  function connect(): void {
    if (client || !getAccessToken()) {
      return
    }
    const protocol = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const stomp = new Client({
      brokerURL: `${protocol}://${window.location.host}/ws`,
      reconnectDelay: 5000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: () => {
        const token = getAccessToken()
        if (!token) {
          void stomp.deactivate()
          return
        }
        stomp.connectHeaders = { Authorization: `Bearer ${token}` }
      },
      onConnect: () => {
        connected.value = true
        stomp.subscribe('/user/queue/notify', handleMessage)
        stomp.subscribe('/topic/announcement', handleAnnouncement)
      },
      onDisconnect: () => {
        connected.value = false
      },
      onWebSocketClose: () => {
        connected.value = false
      },
      onStompError: () => {
        connected.value = false
      },
    })
    client = stomp
    stomp.activate()
    void refreshUnread()
  }

  function disconnect(): void {
    if (client) {
      void client.deactivate()
      client = null
    }
    connected.value = false
    setUnread(0, 0)
  }

  function onMessage(listener: MessageListener): () => void {
    messageListeners.add(listener)
    return () => {
      messageListeners.delete(listener)
    }
  }

  function onAnnouncement(listener: AnnouncementListener): () => void {
    announcementListeners.add(listener)
    return () => {
      announcementListeners.delete(listener)
    }
  }

  return {
    messageUnread,
    announcementUnread,
    connected,
    connect,
    disconnect,
    refreshUnread,
    setUnread,
    onMessage,
    onAnnouncement,
  }
})
