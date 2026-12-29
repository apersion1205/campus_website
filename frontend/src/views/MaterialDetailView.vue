<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'

import * as lib from '@/api/library'
import type { CommentView, MaterialDetail } from '@/api/library'
import { useUserStore } from '@/stores/user'
import { goBack } from '@/utils/navigation'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const md = new MarkdownIt({ html: false, linkify: true, breaks: true })

const detail = ref<MaterialDetail | null>(null)
const loading = ref(false)
const myScore = ref(0)
const commentText = ref('')
const submitting = ref(false)
const replyTarget = ref<{ id: number; nickname: string } | null>(null)
const ratingPending = ref(false)
const materialLikePending = ref(false)
const commentLikePending = ref<number | null>(null)
const commentSort = ref<'latest' | 'hot'>('latest')

const rendered = computed(() => DOMPurify.sanitize(md.render(detail.value?.contentMd || '')))

// 把评论整理为「顶级评论 + 回复列表」两层结构；父评论不存在时退化为顶级评论展示
const commentThreads = computed(() => {
  const list = detail.value?.comments ?? []
  const ids = new Set(list.map((c) => c.id))
  const repliesMap = new Map<number, CommentView[]>()
  const top: CommentView[] = []
  for (const c of list) {
    if (c.parentId && ids.has(c.parentId)) {
      const arr = repliesMap.get(c.parentId) ?? []
      arr.push(c)
      repliesMap.set(c.parentId, arr)
    } else {
      top.push(c)
    }
  }
  const threads = top.map((comment) => {
    const replies = (repliesMap.get(comment.id) ?? []).slice().sort(
      (a, b) => new Date(a.createdAt).getTime() - new Date(b.createdAt).getTime(),
    )
    const threadLikes = (comment.likeCount ?? 0) + replies.reduce((sum, r) => sum + (r.likeCount ?? 0), 0)
    return { comment, replies, threadLikes }
  })
  if (commentSort.value === 'hot') {
    threads.sort((a, b) => b.threadLikes - a.threadLikes
      || new Date(a.comment.createdAt).getTime() - new Date(b.comment.createdAt).getTime())
  } else {
    threads.sort((a, b) => new Date(a.comment.createdAt).getTime() - new Date(b.comment.createdAt).getTime())
  }
  return threads
})

const reportDialog = reactive({
  visible: false,
  saving: false,
  title: '',
  content: '',
  contact: '',
  targetType: 'MATERIAL' as 'MATERIAL' | 'COMMENT',
  targetId: 0,
})

async function load() {
  loading.value = true
  try {
    detail.value = await lib.fetchMaterialDetail(Number(route.params.id))
    myScore.value = detail.value.myRating ?? 0
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载资料失败')
    detail.value = null
  } finally {
    loading.value = false
  }
}

function backToPrevious() {
  goBack(router, { name: 'library' })
}

function requireLogin(): boolean {
  if (userStore.isLoggedIn) return true
  ElMessage.warning('请先登录')
  router.push({ name: 'login', query: { redirect: route.fullPath } })
  return false
}

function goProfile(userId?: number) {
  if (!userId || userId <= 0) return
  router.push({ name: 'user-profile', params: { id: userId } })
}

async function onRate(score: number) {
  if (!detail.value || ratingPending.value) return
  if (!requireLogin()) return
  ratingPending.value = true
  const previous = myScore.value
  try {
    const res = await lib.rateMaterial(detail.value.id, score)
    detail.value.ratingAvg = res.ratingAvg
    detail.value.ratingCount = res.ratingCount
    detail.value.myRating = res.myRating
    myScore.value = res.myRating
    ElMessage.success(`已评分 ${res.myRating} 星，可随时点击星星修改`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评分失败')
    myScore.value = previous
  } finally {
    ratingPending.value = false
  }
}

async function toggleMaterialLike() {
  if (!detail.value || materialLikePending.value) return
  if (!requireLogin()) return
  materialLikePending.value = true
  try {
    const res = await lib.toggleMaterialLike(detail.value.id)
    detail.value.likeCount = res.likeCount
    detail.value.liked = res.liked
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '点赞失败')
  } finally {
    materialLikePending.value = false
  }
}

async function toggleCommentLike(comment: CommentView) {
  if (commentLikePending.value === comment.id) return
  if (!requireLogin()) return
  commentLikePending.value = comment.id
  try {
    const res = await lib.toggleCommentLike(comment.id)
    comment.likeCount = res.likeCount
    comment.liked = res.liked
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '点赞失败')
  } finally {
    commentLikePending.value = null
  }
}

function startReply(comment: CommentView) {
  if (!requireLogin()) return
  replyTarget.value = { id: comment.id, nickname: comment.nickname }
}

function cancelReply() {
  replyTarget.value = null
}

async function removeComment(comment: CommentView) {
  try {
    await ElMessageBox.confirm('确定删除这条评论吗？', '删除评论', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await lib.deleteMaterialComment(comment.id)
    ElMessage.success('评论已删除')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

async function submitComment() {
  if (!detail.value) return
  if (!commentText.value.trim()) {
    ElMessage.warning('请填写评论内容')
    return
  }
  submitting.value = true
  try {
    const created = await lib.addComment(detail.value.id, commentText.value.trim(), replyTarget.value?.id)
    if (created?.status === 'PENDING') {
      ElMessage.success('评论已提交，审核通过后展示')
    } else {
      ElMessage.success(replyTarget.value ? '回复发表成功' : '评论发表成功')
    }
    commentText.value = ''
    replyTarget.value = null
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评论失败')
  } finally {
    submitting.value = false
  }
}

function openReport() {
  if (!detail.value) return
  reportDialog.title = `举报资料：${detail.value.title ?? ''}`.slice(0, 128)
  reportDialog.content = ''
  reportDialog.contact = ''
  reportDialog.targetType = 'MATERIAL'
  reportDialog.targetId = detail.value.id
  reportDialog.visible = true
}

function openReportComment(comment: CommentView) {
  if (!requireLogin()) return
  const preview = comment.content.length > 30 ? comment.content.slice(0, 30) + '…' : comment.content
  reportDialog.title = `举报评论：${preview}`.slice(0, 128)
  reportDialog.content = ''
  reportDialog.contact = ''
  reportDialog.targetType = 'COMMENT'
  reportDialog.targetId = comment.id
  reportDialog.visible = true
}

async function submitReport() {
  if (!detail.value) return
  if (!reportDialog.content.trim()) {
    ElMessage.warning('请填写举报原因')
    return
  }
  reportDialog.saving = true
  try {
    await lib.submitFeedback({
      type: 'REPORT',
      title: reportDialog.title,
      content: reportDialog.content.trim(),
      targetType: reportDialog.targetType,
      targetId: reportDialog.targetId,
      contact: reportDialog.contact.trim() || undefined,
    })
    ElMessage.success('举报已提交，管理员会尽快处理')
    reportDialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交失败')
  } finally {
    reportDialog.saving = false
  }
}

function formatSize(size: number): string {
  if (size < 1024) return `${size} B`
  if (size < 1024 * 1024) return `${(size / 1024).toFixed(1)} KB`
  return `${(size / 1024 / 1024).toFixed(2)} MB`
}

onMounted(load)
</script>

<template>
  <div class="material-page">
    <div class="container narrow">
      <el-button link type="primary" class="back" @click="backToPrevious">‹ 返回上一级</el-button>

      <template v-if="detail">
        <article class="card">
          <header class="head">
            <div>
              <h1>{{ detail.title }}</h1>
              <p class="head__meta">
                <el-tag size="small" effect="plain">
                  {{ detail.category === 'COURSE' ? '课程资料' : '资源分享' }}
                </el-tag>
                <el-tag v-if="detail.origin === 'CRAWLER'" size="small" type="success" effect="plain">开源同步</el-tag>
                <el-tag v-if="detail.status === 'PENDING'" size="small" type="warning" effect="plain">待审核</el-tag>
                <el-tag v-else-if="detail.status === 'REJECTED'" size="small" type="danger" effect="plain">已驳回</el-tag>
                <el-tag v-else-if="detail.status === 'HIDDEN'" size="small" type="info" effect="plain">已下架</el-tag>
                <el-tag v-if="detail.license" size="small" effect="plain">{{ detail.license }}</el-tag>
                <span v-if="detail.courseName">课程：{{ detail.courseName }}</span>
                <span v-if="detail.origin === 'CRAWLER'">来源 {{ detail.sourceName || '开源项目' }}</span>
                <span v-else>
                  上传者
                  <button
                    v-if="detail.uploaderId > 0"
                    type="button"
                    class="inline-user"
                    @click="goProfile(detail.uploaderId)"
                  >{{ detail.uploaderNickname }}</button>
                  <template v-else>{{ detail.uploaderNickname }}</template>
                </span>
                <span>更新于 {{ detail.updatedAt.slice(0, 10) }}</span>
                <span>浏览 {{ detail.viewCount }}</span>
                <a
                  v-if="detail.sourceUrl"
                  :href="detail.sourceUrl"
                  target="_blank"
                  rel="noopener noreferrer"
                >查看原文/来源 ↗</a>
              </p>
            </div>
            <el-button text type="danger" size="small" @click="openReport">举报</el-button>
          </header>

          <div v-if="detail.contentMd" class="markdown-body" v-html="rendered" />
          <p v-else class="empty-tip">该资料没有 Markdown 正文，请查看附件。</p>

          <section v-if="detail.attachments.length > 0" class="attachments">
            <h2>附件（{{ detail.attachments.length }}）</h2>
            <ul>
              <li v-for="file in detail.attachments" :key="file.fileId">
                <a :href="lib.fileDownloadUrl(file.fileId)">{{ file.fileName }}</a>
                <span class="size">{{ formatSize(file.size) }}</span>
              </li>
            </ul>
          </section>
        </article>

        <section class="card rating">
          <div>
            <strong>资料评分</strong>
            <span class="rating__summary">{{ Number(detail.ratingAvg).toFixed(2) }} 分 · {{ detail.ratingCount }} 人评分</span>
            <p class="rating__tip">我的评分可随时点击星星修改</p>
          </div>
          <div class="rating__action">
            <el-button
              round
              :type="detail.liked ? 'primary' : 'default'"
              :plain="!detail.liked"
              :loading="materialLikePending"
              @click="toggleMaterialLike"
            >
              👍 {{ detail.liked ? '已点赞' : '点赞' }} {{ detail.likeCount ?? 0 }}
            </el-button>
            <template v-if="userStore.isLoggedIn">
              <span>我的评分：</span>
              <el-rate v-model="myScore" :disabled="ratingPending" @change="onRate" />
            </template>
            <span v-else class="rating__hint">
              <el-button link type="primary" @click="requireLogin()">登录</el-button>后可评分与点赞
            </span>
          </div>
        </section>

        <section class="card comments">
          <div class="comments__head">
            <h2>评论（{{ detail.comments.length }}）</h2>
            <el-radio-group v-if="detail.comments.length > 1" v-model="commentSort" size="small">
              <el-radio-button value="latest">最新</el-radio-button>
              <el-radio-button value="hot">最热</el-radio-button>
            </el-radio-group>
          </div>
          <p v-if="commentThreads.length === 0" class="empty-tip">暂无评论，来发表第一条吧。</p>
          <ul v-else class="comment-list">
            <li v-for="thread in commentThreads" :key="thread.comment.id" class="comment-item">
              <el-avatar
                :size="36"
                :src="thread.comment.avatarUrl || undefined"
                class="comment-item__avatar"
                @click="goProfile(thread.comment.userId)"
              >
                {{ (thread.comment.nickname || '同').slice(0, 1) }}
              </el-avatar>
              <div class="comment-item__body">
                <div class="comment-item__head">
                  <button type="button" class="comment-item__name" @click="goProfile(thread.comment.userId)">
                    {{ thread.comment.nickname }}
                  </button>
                  <span class="comment-item__time">{{ thread.comment.createdAt }}</span>
                </div>
                <p class="comment-item__content">{{ thread.comment.content }}</p>
                <div class="comment-item__actions">
                  <el-button
                    link
                    size="small"
                    :type="thread.comment.liked ? 'primary' : 'default'"
                    :loading="commentLikePending === thread.comment.id"
                    @click="toggleCommentLike(thread.comment)"
                  >
                    👍 {{ thread.comment.likeCount ?? 0 }}
                  </el-button>
                  <el-button link size="small" @click="startReply(thread.comment)">回复</el-button>
                  <el-button link size="small" type="danger" @click="openReportComment(thread.comment)">举报</el-button>
                  <el-button v-if="thread.comment.mine" link size="small" type="danger" @click="removeComment(thread.comment)">
                    删除
                  </el-button>
                </div>

                <ul v-if="thread.replies.length > 0" class="reply-list">
                  <li v-for="reply in thread.replies" :key="reply.id" class="reply-item">
                    <el-avatar
                      :size="28"
                      :src="reply.avatarUrl || undefined"
                      class="comment-item__avatar"
                      @click="goProfile(reply.userId)"
                    >
                      {{ (reply.nickname || '同').slice(0, 1) }}
                    </el-avatar>
                    <div class="comment-item__body">
                      <div class="comment-item__head">
                        <span class="comment-item__who">
                          <button type="button" class="comment-item__name" @click="goProfile(reply.userId)">
                            {{ reply.nickname }}
                          </button>
                          <template v-if="reply.replyToNickname">
                            <span class="reply-to">回复</span>
                            <button
                              type="button"
                              class="comment-item__name"
                              @click="goProfile(reply.replyToUserId)"
                            >@{{ reply.replyToNickname }}</button>
                          </template>
                        </span>
                        <span class="comment-item__time">{{ reply.createdAt }}</span>
                      </div>
                      <p class="comment-item__content">{{ reply.content }}</p>
                      <div class="comment-item__actions">
                        <el-button
                          link
                          size="small"
                          :type="reply.liked ? 'primary' : 'default'"
                          :loading="commentLikePending === reply.id"
                          @click="toggleCommentLike(reply)"
                        >
                          👍 {{ reply.likeCount ?? 0 }}
                        </el-button>
                        <el-button link size="small" @click="startReply(reply)">回复</el-button>
                        <el-button link size="small" type="danger" @click="openReportComment(reply)">举报</el-button>
                        <el-button v-if="reply.mine" link size="small" type="danger" @click="removeComment(reply)">
                          删除
                        </el-button>
                      </div>
                    </div>
                  </li>
                </ul>
              </div>
            </li>
          </ul>
          <div v-if="userStore.isLoggedIn" class="comment-form">
            <div v-if="replyTarget" class="reply-tip">
              正在回复 <strong>@{{ replyTarget.nickname }}</strong>
              <el-button link type="primary" size="small" @click="cancelReply">取消回复</el-button>
            </div>
            <el-input
              v-model="commentText"
              type="textarea"
              :rows="3"
              maxlength="1000"
              show-word-limit
              :placeholder="replyTarget ? `回复 @${replyTarget.nickname}：` : '写下你的评论（命中敏感词的内容需审核后展示）'"
            />
            <el-button type="primary" :loading="submitting" @click="submitComment">
              {{ replyTarget ? '发表回复' : '发表评论' }}
            </el-button>
          </div>
          <p v-else class="empty-tip">
            <el-button link type="primary" @click="requireLogin()">登录</el-button>后参与评论与评分
          </p>
        </section>
      </template>
      <el-skeleton v-else :rows="8" animated />
    </div>

    <el-dialog v-model="reportDialog.visible" :title="reportDialog.targetType === 'COMMENT' ? '举报评论' : '举报资料'" width="min(480px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="举报原因" required>
          <el-input v-model="reportDialog.content" type="textarea" :rows="4" maxlength="5000" placeholder="请描述违规内容或原因" />
        </el-form-item>
        <el-form-item label="联系方式（可选）">
          <el-input v-model="reportDialog.contact" maxlength="64" placeholder="便于管理员反馈处理结果" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="reportDialog.visible = false">取消</el-button>
        <el-button type="danger" :loading="reportDialog.saving" @click="submitReport">提交举报</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.material-page {
  padding: 24px 0 56px;
}

.narrow {
  max-width: 900px;
}

.back {
  margin-bottom: 10px;
}

.card {
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  padding: 20px;
  margin-bottom: 16px;
}

.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.head h1 {
  margin: 0 0 6px;
  font-size: 26.4px;
}

.head__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px 12px;
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.inline-user,
.comment-item__name {
  padding: 0;
  border: none;
  background: transparent;
  color: var(--campus-primary);
  font: inherit;
  cursor: pointer;
}

.inline-user:hover,
.comment-item__name:hover {
  text-decoration: underline;
}

.markdown-body {
  font-size: 18px;
  line-height: 1.75;
  overflow-wrap: anywhere;
}

.markdown-body :deep(h1),
.markdown-body :deep(h2),
.markdown-body :deep(h3) {
  margin: 1.2em 0 0.5em;
  line-height: 1.35;
}

.markdown-body :deep(pre) {
  padding: 12px;
  border-radius: 8px;
  background: #0f172a;
  color: #e2e8f0;
  overflow-x: auto;
}

.markdown-body :deep(code) {
  padding: 1px 5px;
  border-radius: 4px;
  background: #f1f5f9;
  font-size: 0.9em;
}

.markdown-body :deep(pre code) {
  padding: 0;
  background: transparent;
}

.markdown-body :deep(blockquote) {
  margin: 0.8em 0;
  padding: 4px 12px;
  border-left: 3px solid var(--campus-primary);
  background: var(--campus-primary-soft);
}

.markdown-body :deep(table) {
  border-collapse: collapse;
}

.markdown-body :deep(th),
.markdown-body :deep(td) {
  border: 1px solid var(--campus-border);
  padding: 4px 10px;
}

.attachments {
  margin-top: 18px;
  padding-top: 14px;
  border-top: 1px solid var(--campus-border);
}

.attachments h2,
.comments h2 {
  margin: 0 0 10px;
  font-size: 19.2px;
}

.comments__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.comments__head h2 {
  margin: 0;
}

.attachments ul {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.attachments li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 12px;
  border: 1px solid var(--campus-border);
  border-radius: 8px;
  font-size: 16.8px;
}

.attachments a {
  color: var(--campus-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.size {
  flex-shrink: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.rating {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.rating__summary {
  margin-left: 10px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.rating__tip {
  margin: 4px 0 0;
  color: var(--campus-text-secondary);
  font-size: 13.2px;
}

.rating__action {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
  font-size: 15.6px;
}

.rating__hint {
  color: var(--campus-text-secondary);
}

.comment-list {
  list-style: none;
  margin: 0 0 14px;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.comment-item {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 12px;
  border-radius: 8px;
  background: var(--campus-bg);
}

.comment-item__avatar {
  flex-shrink: 0;
  background: var(--campus-primary);
  color: #ffffff;
  font-size: 16px;
  cursor: pointer;
}

.comment-item__body {
  flex: 1;
  min-width: 0;
}

.comment-item__head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 8px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  margin-bottom: 4px;
}

.comment-item__who {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  flex-wrap: wrap;
}

.comment-item__name {
  color: var(--campus-text);
  font-size: 15.6px;
  font-weight: 600;
}

.comment-item__time {
  flex-shrink: 0;
}

.reply-to {
  color: var(--campus-text-secondary);
  font-size: 13.2px;
}

.comment-item__content {
  margin: 0;
  font-size: 16.8px;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.comment-item__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 4px;
  margin-top: 4px;
}

.reply-list {
  list-style: none;
  margin: 10px 0 0;
  padding: 10px 0 0 0;
  border-top: 1px dashed var(--campus-border);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.reply-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.comment-form {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 8px;
}

.comment-form .el-textarea {
  width: 100%;
}

.reply-tip {
  align-self: flex-start;
  display: flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border-radius: 8px;
  background: var(--campus-primary-soft);
  font-size: 14.4px;
}

.empty-tip {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  margin: 6px 0;
}
</style>
