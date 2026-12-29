<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as msgApi from '@/api/messages'
import type { AnnouncementItem, ConversationItem, MessageAttachment, MessageItem, UserBrief } from '@/api/messages'
import { useNotifyStore } from '@/stores/notify'
import { formatDateTime, relativeTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const notifyStore = useNotifyStore()

// ---------- 会话列表 ----------
const conversations = ref<ConversationItem[]>([])
const activeKind = ref<'none' | 'announcements' | 'chat'>('none')
const activeId = ref<number | null>(null)
const mobileDetail = ref(false)
const activeConv = computed(() => conversations.value.find((c) => c.id === activeId.value) ?? null)

async function loadConversations(): Promise<void> {
  try {
    conversations.value = await msgApi.fetchConversations()
    if (activeKind.value === 'chat' && activeId.value !== null && !conversations.value.some((c) => c.id === activeId.value)) {
      // 当前会话被删除或不存在时回到空白状态
      activeKind.value = 'none'
      activeId.value = null
      mobileDetail.value = false
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '会话加载失败')
  }
}

async function selectConversation(conversation: ConversationItem): Promise<void> {
  activeKind.value = 'chat'
  activeId.value = conversation.id
  mobileDetail.value = true
  await loadMessages()
  // 阅读后未读数会变化
  await loadConversations()
  await notifyStore.refreshUnread()
}

async function selectAnnouncements(): Promise<void> {
  activeKind.value = 'announcements'
  activeId.value = null
  mobileDetail.value = true
  await loadAnnouncements()
}

async function deleteConversation(conversation: ConversationItem): Promise<void> {
  try {
    await ElMessageBox.confirm(`确定删除与「${conversation.peerNickname}」的会话吗？仅对自己隐藏。`, '删除会话', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await msgApi.hideConversation(conversation.id)
    ElMessage.success('已删除会话')
    if (activeId.value === conversation.id) {
      activeKind.value = 'none'
      activeId.value = null
      mobileDetail.value = false
    }
    await loadConversations()
    await notifyStore.refreshUnread()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

// ---------- 聊天消息 ----------
const messages = ref<MessageItem[]>([])
const messagesLoading = ref(false)
const sending = ref(false)
const draft = ref('')
const pendingFiles = ref<File[]>([])
const fileInput = ref<HTMLInputElement | null>(null)
const messageListRef = ref<HTMLElement | null>(null)

function scrollToBottom(): void {
  void nextTick(() => {
    const el = messageListRef.value
    if (el) {
      el.scrollTop = el.scrollHeight
    }
  })
}

async function loadMessages(): Promise<void> {
  if (activeId.value === null) {
    return
  }
  messagesLoading.value = true
  try {
    const page = await msgApi.fetchMessages(activeId.value, 1, 100)
    messages.value = page.records
    scrollToBottom()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '消息加载失败')
  } finally {
    messagesLoading.value = false
  }
}

function pickFiles(): void {
  fileInput.value?.click()
}

function onFilesChange(event: Event): void {
  const input = event.target as HTMLInputElement
  const selected = Array.from(input.files ?? [])
  for (const file of selected) {
    if (pendingFiles.value.length >= 5) {
      ElMessage.warning('单条消息最多 5 个附件')
      break
    }
    if (file.size > 20 * 1024 * 1024) {
      ElMessage.warning(`「${file.name}」超过 20MB，无法发送`)
      continue
    }
    pendingFiles.value.push(file)
  }
  input.value = ''
}

async function send(): Promise<void> {
  if (!activeConv.value || sending.value) {
    return
  }
  const content = draft.value.trim()
  if (!content && pendingFiles.value.length === 0) {
    ElMessage.warning('请输入消息内容或添加附件')
    return
  }
  sending.value = true
  try {
    await msgApi.sendMessage(activeConv.value.peerId, content, pendingFiles.value)
    draft.value = ''
    pendingFiles.value = []
    await loadMessages()
    await loadConversations()
    await notifyStore.refreshUnread()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发送失败')
  } finally {
    sending.value = false
  }
}

async function downloadAttachment(attachment: MessageAttachment): Promise<void> {
  try {
    await msgApi.downloadMessageAttachment(attachment.fileId, attachment.fileName)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '下载失败')
  }
}

// ---------- 系统公告 ----------
const announcements = ref<AnnouncementItem[]>([])
const annTotal = ref(0)
const annPage = ref(1)
const annSize = 10
const annLoading = ref(false)
const annDetail = reactive({ visible: false, loading: false, item: null as AnnouncementItem | null })

async function loadAnnouncements(): Promise<void> {
  annLoading.value = true
  try {
    const page = await msgApi.fetchAnnouncements(annPage.value, annSize)
    announcements.value = page.records
    annTotal.value = page.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '公告加载失败')
  } finally {
    annLoading.value = false
  }
}

async function openAnnouncement(id: number): Promise<void> {
  annDetail.visible = true
  annDetail.loading = true
  annDetail.item = null
  try {
    annDetail.item = await msgApi.fetchAnnouncementDetail(id)
    await loadAnnouncements()
    await notifyStore.refreshUnread()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '公告加载失败')
    annDetail.visible = false
  } finally {
    annDetail.loading = false
  }
}

// ---------- 发私信弹窗 ----------
const composeDialog = reactive({
  visible: false,
  sending: false,
  searching: false,
  receiverId: null as number | null,
  content: '',
  options: [] as UserBrief[],
})

function openCompose(): void {
  composeDialog.receiverId = null
  composeDialog.content = ''
  composeDialog.options = []
  composeDialog.visible = true
}

async function searchRemote(keyword: string): Promise<void> {
  const kw = keyword.trim()
  if (!kw) {
    composeDialog.options = []
    return
  }
  composeDialog.searching = true
  try {
    composeDialog.options = await msgApi.searchUsers(kw)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '搜索失败')
  } finally {
    composeDialog.searching = false
  }
}

async function submitCompose(): Promise<void> {
  if (!composeDialog.receiverId) {
    ElMessage.warning('请选择接收用户')
    return
  }
  const content = composeDialog.content.trim()
  if (!content) {
    ElMessage.warning('请输入消息内容')
    return
  }
  composeDialog.sending = true
  try {
    const message = await msgApi.sendMessage(composeDialog.receiverId, content)
    composeDialog.visible = false
    activeKind.value = 'chat'
    activeId.value = message.conversationId
    mobileDetail.value = true
    await loadConversations()
    await loadMessages()
    await notifyStore.refreshUnread()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发送失败')
  } finally {
    composeDialog.sending = false
  }
}

// ---------- 实时推送 ----------
let unsubscribeMessage: (() => void) | null = null
let unsubscribeAnnouncement: (() => void) | null = null

onMounted(async () => {
  await loadConversations()
  await notifyStore.refreshUnread()
  const peerId = Number(route.query.peerId)
  if (Number.isFinite(peerId) && peerId > 0) {
    const existing = conversations.value.find((c) => c.peerId === peerId)
    if (existing) {
      await selectConversation(existing)
    } else {
      const peerNickname = typeof route.query.peerNickname === 'string' && route.query.peerNickname
        ? route.query.peerNickname : '同学'
      composeDialog.options = [{ id: peerId, nickname: peerNickname, studentNoMasked: '' }]
      composeDialog.receiverId = peerId
      composeDialog.content = ''
      composeDialog.visible = true
    }
  } else if (route.query.tab === 'announcements') {
    await selectAnnouncements()
  } else if (route.query.conversation) {
    const id = Number(route.query.conversation)
    const target = conversations.value.find((c) => c.id === id)
    if (target) {
      await selectConversation(target)
    }
  }
  unsubscribeMessage = notifyStore.onMessage((payload) => {
    if (activeKind.value === 'chat' && payload.conversationId === activeId.value) {
      void loadMessages().then(() => notifyStore.refreshUnread())
    } else {
      void loadConversations()
    }
  })
  unsubscribeAnnouncement = notifyStore.onAnnouncement(() => {
    if (activeKind.value === 'announcements') {
      void loadAnnouncements()
    }
  })
})

onBeforeUnmount(() => {
  unsubscribeMessage?.()
  unsubscribeAnnouncement?.()
})
</script>

<template>
  <div class="page">
    <div class="container">
      <header class="head">
        <div>
          <h1>站内信</h1>
          <p>与校内同学私信交流，查看管理员发布的系统公告。</p>
        </div>
        <el-button type="primary" @click="openCompose">发私信</el-button>
      </header>

      <div class="inbox" :class="{ 'inbox--detail': mobileDetail }">
        <aside class="inbox__side">
          <button
            class="side-ann"
            :class="{ 'side-ann--active': activeKind === 'announcements' }"
            type="button"
            @click="selectAnnouncements"
          >
            <span class="side-ann__title">📢 系统公告</span>
            <span v-if="notifyStore.announcementUnread > 0" class="dot">{{ notifyStore.announcementUnread }}</span>
          </button>
          <h3 class="side__label">私信会话</h3>
          <p v-if="conversations.length === 0" class="side__empty">暂无私信，点击右上角「发私信」开始聊天</p>
          <button
            v-for="c in conversations"
            :key="c.id"
            class="side-conv"
            :class="{ 'side-conv--active': activeKind === 'chat' && activeId === c.id }"
            type="button"
            @click="selectConversation(c)"
          >
            <span class="side-conv__top">
              <strong class="side-conv__name">{{ c.peerNickname }}</strong>
              <span class="side-conv__time">{{ c.lastMessageAt ? relativeTime(c.lastMessageAt) : '' }}</span>
            </span>
            <span class="side-conv__bottom">
              <span class="side-conv__preview">{{ c.lastMessagePreview || '暂无消息' }}</span>
              <span v-if="c.unreadCount > 0" class="dot">{{ c.unreadCount }}</span>
            </span>
          </button>
        </aside>

        <section class="inbox__main">
          <!-- 会话聊天 -->
          <template v-if="activeKind === 'chat' && activeConv">
            <div class="chat-head">
              <button class="back-btn" type="button" aria-label="返回列表" @click="mobileDetail = false">‹</button>
              <button
                type="button"
                class="chat-head__name chat-head__name--link"
                title="查看个人主页"
                @click="router.push({ name: 'user-profile', params: { id: activeConv.peerId } })"
              >{{ activeConv.peerNickname }}</button>
              <el-button link type="danger" size="small" @click="deleteConversation(activeConv)">删除会话</el-button>
            </div>
            <div ref="messageListRef" v-loading="messagesLoading" class="chat-body">
              <div v-for="m in messages" :key="m.id" class="msg" :class="{ 'msg--mine': m.mine }">
                <div class="msg__content">
                  <div class="msg__bubble">
                    <p v-if="m.content" class="msg__text">{{ m.content }}</p>
                    <div v-if="m.attachments && m.attachments.length > 0" class="msg__atts">
                      <button
                        v-for="att in m.attachments"
                        :key="att.fileId"
                        class="att"
                        type="button"
                        :title="`下载 ${att.fileName}`"
                        @click="downloadAttachment(att)"
                      >
                        📎 {{ att.fileName }}
                      </button>
                    </div>
                  </div>
                  <span class="msg__time">{{ formatDateTime(m.createdAt).slice(5, 16) }}</span>
                </div>
              </div>
              <p v-if="!messagesLoading && messages.length === 0" class="empty">还没有消息，打个招呼吧</p>
            </div>
            <div class="composer">
              <div v-if="pendingFiles.length > 0" class="composer__files">
                <el-tag
                  v-for="(file, idx) in pendingFiles"
                  :key="`${file.name}-${idx}`"
                  size="small"
                  closable
                  @close="pendingFiles.splice(idx, 1)"
                >
                  {{ file.name }}
                </el-tag>
              </div>
              <div class="composer__row">
                <el-button circle title="添加附件（最多 5 个，单个不超过 20MB）" @click="pickFiles">📎</el-button>
                <input ref="fileInput" type="file" multiple hidden @change="onFilesChange" />
                <el-input
                  v-model="draft"
                  type="textarea"
                  :autosize="{ minRows: 1, maxRows: 4 }"
                  maxlength="2000"
                  placeholder="输入消息，Enter 发送，Shift+Enter 换行"
                  @keydown.enter.exact.prevent="send"
                />
                <el-button type="primary" :loading="sending" @click="send">发送</el-button>
              </div>
            </div>
          </template>

          <!-- 系统公告列表 -->
          <template v-else-if="activeKind === 'announcements'">
            <div class="chat-head">
              <button class="back-btn" type="button" aria-label="返回列表" @click="mobileDetail = false">‹</button>
              <strong class="chat-head__name">系统公告</strong>
              <el-button link size="small" @click="loadAnnouncements">刷新</el-button>
            </div>
            <div v-loading="annLoading" class="ann-list">
              <article v-for="a in announcements" :key="a.id" class="ann-item" @click="openAnnouncement(a.id)">
                <div class="ann-item__main">
                  <h3>
                    {{ a.title }}
                    <el-tag v-if="a.important" size="small" type="warning" effect="dark">重要</el-tag>
                    <el-tag v-if="!a.read" size="small" type="danger" effect="dark">未读</el-tag>
                  </h3>
                  <p>{{ a.senderNickname || '管理员' }} · {{ formatDateTime(a.createdAt) }}</p>
                </div>
                <span class="ann-item__arrow">›</span>
              </article>
              <p v-if="!annLoading && announcements.length === 0" class="empty">暂无系统公告</p>
              <el-pagination
                v-if="annTotal > annSize"
                v-model:current-page="annPage"
                :page-size="annSize"
                :total="annTotal"
                layout="prev, pager, next"
                class="pager"
                @current-change="loadAnnouncements"
              />
            </div>
          </template>

          <div v-else class="placeholder">
            <p>← 选择左侧会话查看消息</p>
            <p>或点击「系统公告」查看管理员通知</p>
          </div>
        </section>
      </div>
    </div>

    <!-- 发私信弹窗 -->
    <el-dialog v-model="composeDialog.visible" title="发私信" width="min(480px, 92vw)">
      <el-select
        v-model="composeDialog.receiverId"
        filterable
        remote
        :remote-method="searchRemote"
        :loading="composeDialog.searching"
        placeholder="输入学号或昵称搜索用户"
        style="width: 100%"
      >
        <el-option
          v-for="u in composeDialog.options"
          :key="u.id"
          :label="`${u.nickname}（${u.studentNoMasked || '学号已隐藏'}）`"
          :value="u.id"
        />
      </el-select>
      <el-input
        v-model="composeDialog.content"
        type="textarea"
        :rows="4"
        maxlength="2000"
        show-word-limit
        placeholder="输入消息内容"
        style="margin-top: 12px"
      />
      <template #footer>
        <el-button @click="composeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="composeDialog.sending" @click="submitCompose">发送</el-button>
      </template>
    </el-dialog>

    <!-- 公告详情 -->
    <el-dialog v-model="annDetail.visible" :title="annDetail.item?.title || '公告详情'" width="min(620px, 92vw)">
      <div v-loading="annDetail.loading" class="ann-detail">
        <template v-if="annDetail.item">
          <p class="ann-detail__meta">
            {{ annDetail.item.senderNickname || '管理员' }} · {{ formatDateTime(annDetail.item.createdAt) }}
          </p>
          <p class="ann-detail__content">{{ annDetail.item.content }}</p>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin: 0 0 14px;
}

.head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.head p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.inbox {
  display: grid;
  grid-template-columns: 280px minmax(0, 1fr);
  gap: 12px;
  min-height: 560px;
  height: calc(100vh - 240px);
  max-height: 720px;
}

.inbox__side {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding: 10px;
  overflow-y: auto;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.inbox__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  overflow: hidden;
}

.side-ann {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border: none;
  border-radius: 10px;
  background: var(--campus-primary-soft);
  color: var(--campus-primary);
  font-weight: 600;
  cursor: pointer;
  text-align: left;
}

.side-ann--active {
  outline: 2px solid var(--campus-primary);
}

.side__label {
  margin: 8px 4px 2px;
  font-size: 14.4px;
  font-weight: 600;
  color: var(--campus-text-secondary);
}

.side__empty {
  margin: 4px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.side-conv {
  display: flex;
  flex-direction: column;
  gap: 2px;
  width: 100%;
  padding: 9px 10px;
  border: 1px solid transparent;
  border-radius: 10px;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.side-conv:hover {
  background: var(--campus-bg);
}

.side-conv--active {
  background: var(--campus-primary-soft);
  border-color: #c9d8ff;
}

.side-conv__top,
.side-conv__bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.side-conv__name {
  font-size: 16.8px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.side-conv__time {
  flex-shrink: 0;
  font-size: 13.2px;
  color: var(--campus-text-secondary);
}

.side-conv__preview {
  flex: 1;
  min-width: 0;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dot {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 9px;
  background: #ef4444;
  color: #fff;
  font-size: 13.2px;
  font-weight: 600;
}

.chat-head {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 14px;
  border-bottom: 1px solid var(--campus-border);
}

.chat-head__name {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chat-head__name--link {
  padding: 0;
  border: none;
  background: transparent;
  font: inherit;
  font-weight: 600;
  text-align: left;
  cursor: pointer;
}

.chat-head__name--link:hover {
  color: var(--campus-primary);
}

.back-btn {
  display: none;
  padding: 0 6px;
  border: none;
  background: transparent;
  font-size: 26.4px;
  line-height: 1;
  color: var(--campus-text-secondary);
  cursor: pointer;
}

.chat-body {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 14px;
  overflow-y: auto;
  background: var(--campus-bg);
}

.msg {
  display: flex;
  justify-content: flex-start;
}

.msg--mine {
  justify-content: flex-end;
}

.msg__content {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  max-width: min(78%, 520px);
  gap: 2px;
}

.msg--mine .msg__content {
  align-items: flex-end;
}

.msg__bubble {
  padding: 8px 12px;
  border-radius: 12px;
  background: #fff;
  border: 1px solid var(--campus-border);
  overflow-wrap: anywhere;
}

.msg--mine .msg__bubble {
  background: var(--campus-primary);
  border-color: var(--campus-primary);
  color: #fff;
}

.msg__text {
  margin: 0;
  white-space: pre-wrap;
  font-size: 16.8px;
  line-height: 1.6;
}

.msg__atts {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-top: 4px;
}

.msg__text + .msg__atts {
  margin-top: 8px;
  padding-top: 6px;
  border-top: 1px solid rgba(255, 255, 255, 0.25);
}

.att {
  padding: 4px 8px;
  border: 1px solid currentColor;
  border-radius: 8px;
  background: transparent;
  color: inherit;
  font-size: 14.4px;
  text-align: left;
  cursor: pointer;
  opacity: 0.9;
}

.att:hover {
  opacity: 1;
  text-decoration: underline;
}

.msg__time {
  font-size: 13.2px;
  color: var(--campus-text-secondary);
}

.composer {
  padding: 10px 12px;
  border-top: 1px solid var(--campus-border);
}

.composer__files {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.composer__row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.composer__row .el-textarea {
  flex: 1;
}

.ann-list {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 14px;
  overflow-y: auto;
}

.ann-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  cursor: pointer;
}

.ann-item:hover {
  border-color: var(--campus-primary);
}

.ann-item__main {
  min-width: 0;
}

.ann-item h3 {
  display: flex;
  align-items: center;
  gap: 6px;
  margin: 0 0 4px;
  font-size: 18px;
}

.ann-item p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.ann-item__arrow {
  font-size: 21.6px;
  color: var(--campus-text-secondary);
}

.ann-detail {
  min-height: 100px;
}

.ann-detail__meta {
  margin: 0 0 12px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.ann-detail__content {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.75;
  font-size: 16.8px;
}

.placeholder {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 6px;
  color: var(--campus-text-secondary);
  font-size: 16.8px;
}

.placeholder p {
  margin: 0;
}

.empty {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  text-align: center;
}

.pager {
  justify-content: center;
  margin-top: 8px;
}

@media (max-width: 767px) {
  .inbox {
    grid-template-columns: 1fr;
    height: calc(100vh - 220px);
    min-height: 480px;
  }

  .inbox--detail .inbox__side {
    display: none;
  }

  .inbox:not(.inbox--detail) .inbox__main {
    display: none;
  }

  .back-btn {
    display: inline-flex;
    align-items: center;
  }
}
</style>
