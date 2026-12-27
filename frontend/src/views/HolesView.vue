<script setup lang="ts">
import { onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as community from '@/api/community'
import type { HoleCommentItem, HolePostItem } from '@/api/community'
import { submitFeedback } from '@/api/library'
import { useUserStore } from '@/stores/user'
import { relativeTime } from '@/utils/format'
import { compressImage } from '@/utils/image'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

// ---------- 列表 ----------
const sort = ref<'latest' | 'hot'>('latest')
const page = ref(1)
const size = 10
const total = ref(0)
const posts = ref<HolePostItem[]>([])
const loading = ref(false)
const likingIds = new Set<number>()

async function loadPosts(): Promise<void> {
  loading.value = true
  try {
    const result = await community.fetchHoles({ sort: sort.value, page: page.value, size })
    posts.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function onSortChange(): void {
  page.value = 1
  void loadPosts()
}

function requireLogin(): boolean {
  if (userStore.isLoggedIn) {
    return true
  }
  void router.push({ name: 'login', query: { redirect: route.fullPath } })
  return false
}

// ---------- 发帖 ----------
const MAX_IMAGES = 9
const publishDialog = reactive({ visible: false, submitting: false, compressing: false })
const postContent = ref('')
const postImages = ref<File[]>([])
const postPreviews = ref<string[]>([])
const imageInput = ref<HTMLInputElement | null>(null)

function openPublish(): void {
  if (!requireLogin()) {
    return
  }
  postContent.value = ''
  clearImages()
  publishDialog.visible = true
}

function clearImages(): void {
  postPreviews.value.forEach((url) => URL.revokeObjectURL(url))
  postImages.value = []
  postPreviews.value = []
}

async function onImagesChange(event: Event): Promise<void> {
  const input = event.target as HTMLInputElement
  const files = Array.from(input.files ?? [])
  input.value = ''
  if (files.length === 0) {
    return
  }
  if (postImages.value.length + files.length > MAX_IMAGES) {
    ElMessage.warning(`最多上传 ${MAX_IMAGES} 张图片`)
    return
  }
  publishDialog.compressing = true
  try {
    for (const file of files) {
      if (!file.type.startsWith('image/')) {
        ElMessage.warning(`「${file.name}」不是图片文件`)
        continue
      }
      try {
        const compressed = await compressImage(file, { maxSide: 1280, quality: 0.8 })
        postImages.value.push(compressed)
        postPreviews.value.push(URL.createObjectURL(compressed))
      } catch (error) {
        ElMessage.warning(error instanceof Error ? error.message : '图片处理失败')
      }
    }
  } finally {
    publishDialog.compressing = false
  }
}

function removeImage(index: number): void {
  URL.revokeObjectURL(postPreviews.value[index])
  postPreviews.value.splice(index, 1)
  postImages.value.splice(index, 1)
}

async function submitPost(): Promise<void> {
  const content = postContent.value.trim()
  if (!content) {
    ElMessage.warning('请填写树洞内容')
    return
  }
  publishDialog.submitting = true
  try {
    const created = await community.createHole(content, postImages.value)
    publishDialog.visible = false
    clearImages()
    postContent.value = ''
    if (created.status === 'PENDING') {
      ElMessage.success('内容包含敏感词，已提交管理员审核，通过后展示')
    } else {
      ElMessage.success('发布成功')
    }
    page.value = 1
    await loadPosts()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发布失败')
  } finally {
    publishDialog.submitting = false
  }
}

// ---------- 点赞 / 删除 / 举报 ----------
async function toggleLike(post: HolePostItem): Promise<void> {
  if (!requireLogin() || likingIds.has(post.id)) {
    return
  }
  likingIds.add(post.id)
  try {
    const result = await community.toggleHoleLike(post.id)
    post.liked = result.liked
    post.likeCount = result.likeCount
    if (detailPost.value && detailPost.value.id === post.id) {
      detailPost.value.liked = result.liked
      detailPost.value.likeCount = result.likeCount
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  } finally {
    likingIds.delete(post.id)
  }
}

async function deletePost(post: HolePostItem): Promise<void> {
  try {
    await ElMessageBox.confirm('确定删除这条树洞吗？删除后不可恢复。', '删除树洞', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await community.deleteHole(post.id)
    ElMessage.success('已删除')
    if (detail.visible && detailPost.value?.id === post.id) {
      detail.visible = false
    }
    await loadPosts()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

const reportDialog = reactive({ visible: false, submitting: false, targetId: 0, reason: '' })

function openReport(post: HolePostItem): void {
  reportDialog.targetId = post.id
  reportDialog.reason = ''
  reportDialog.visible = true
}

async function submitReport(): Promise<void> {
  const reason = reportDialog.reason.trim()
  if (!reason) {
    ElMessage.warning('请填写举报原因')
    return
  }
  reportDialog.submitting = true
  try {
    await submitFeedback({
      type: 'REPORT',
      title: `举报树洞帖子 #${reportDialog.targetId}`,
      content: reason,
      targetType: 'POST',
      targetId: reportDialog.targetId,
    })
    ElMessage.success('举报已提交，管理员会尽快处理')
    reportDialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '举报失败')
  } finally {
    reportDialog.submitting = false
  }
}

// ---------- 详情与评论 ----------
const detail = reactive({ visible: false, loading: false })
const detailPost = ref<HolePostItem | null>(null)
const comments = ref<HoleCommentItem[]>([])
const commentDraft = ref('')
const commentSending = ref(false)
const replyTarget = ref<HoleCommentItem | null>(null)
const commentInputRef = ref<{ focus: () => void } | null>(null)

async function loadDetail(id: number): Promise<void> {
  detail.loading = true
  try {
    const data = await community.fetchHoleDetail(id)
    detailPost.value = data.post
    comments.value = data.comments
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
    detail.visible = false
  } finally {
    detail.loading = false
  }
}

async function openDetail(post: HolePostItem): Promise<void> {
  detailPost.value = null
  comments.value = []
  replyTarget.value = null
  commentDraft.value = ''
  detail.visible = true
  await loadDetail(post.id)
}

function startReply(comment: HoleCommentItem): void {
  if (!requireLogin()) {
    return
  }
  replyTarget.value = comment
  commentInputRef.value?.focus()
}

async function submitComment(): Promise<void> {
  if (!detailPost.value) {
    return
  }
  if (!requireLogin()) {
    return
  }
  const content = commentDraft.value.trim()
  if (!content) {
    ElMessage.warning('请输入评论内容')
    return
  }
  commentSending.value = true
  try {
    const created = await community.addHoleComment(detailPost.value.id, content, replyTarget.value?.id)
    commentDraft.value = ''
    replyTarget.value = null
    if (created.status === 'PENDING') {
      ElMessage.success('评论包含敏感词，已提交管理员审核')
    } else {
      ElMessage.success('评论成功')
    }
    await loadDetail(detailPost.value.id)
    await loadPosts()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评论失败')
  } finally {
    commentSending.value = false
  }
}

async function deleteComment(comment: HoleCommentItem): Promise<void> {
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
    await community.deleteHoleComment(comment.id)
    ElMessage.success('已删除')
    if (detailPost.value) {
      await loadDetail(detailPost.value.id)
      await loadPosts()
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

onMounted(loadPosts)

onBeforeUnmount(() => {
  clearImages()
})
</script>

<template>
  <div class="page">
    <div class="container container--narrow">
      <header class="head">
        <div>
          <h1>树洞</h1>
          <p>匿名分享校园生活点滴。前台匿名，后台可追溯，请文明发言。</p>
        </div>
        <el-button type="primary" @click="openPublish">发布树洞</el-button>
      </header>

      <div class="toolbar">
        <el-radio-group v-model="sort" size="small" @change="onSortChange">
          <el-radio-button value="latest">最新</el-radio-button>
          <el-radio-button value="hot">热门</el-radio-button>
        </el-radio-group>
        <el-button size="small" @click="loadPosts">刷新</el-button>
      </div>

      <div v-loading="loading" class="feed">
        <article v-for="post in posts" :key="post.id" class="card">
          <div class="card__head">
            <span class="avatar">{{ post.anonAlias.slice(0, 2) }}</span>
            <div class="card__who">
              <strong>{{ post.anonAlias }}</strong>
              <span>{{ relativeTime(post.createdAt) }}</span>
            </div>
            <el-tag v-if="post.mine" size="small" effect="plain">我的</el-tag>
          </div>

          <p class="card__content" @click="openDetail(post)">{{ post.content }}</p>

          <div v-if="post.images && post.images.length > 0" class="card__images">
            <el-image
              v-for="(url, idx) in post.images"
              :key="idx"
              :src="url"
              :preview-src-list="post.images"
              :initial-index="idx"
              fit="cover"
              lazy
              class="card__image"
              preview-teleported
            />
          </div>

          <div class="card__actions">
            <button class="action" :class="{ 'action--liked': post.liked }" type="button" @click="toggleLike(post)">
              {{ post.liked ? '♥' : '♡' }} {{ post.likeCount }}
            </button>
            <button class="action" type="button" @click="openDetail(post)">💬 {{ post.commentCount }}</button>
            <span class="spacer" />
            <button class="action action--muted" type="button" @click="openReport(post)">举报</button>
            <button v-if="post.mine" class="action action--danger" type="button" @click="deletePost(post)">删除</button>
          </div>
        </article>

        <p v-if="!loading && posts.length === 0" class="empty">还没有树洞内容，来发布第一条吧</p>
        <el-pagination
          v-if="total > size"
          v-model:current-page="page"
          :page-size="size"
          :total="total"
          layout="prev, pager, next"
          class="pager"
          @current-change="loadPosts"
        />
      </div>
    </div>

    <!-- 发布弹窗 -->
    <el-dialog v-model="publishDialog.visible" title="发布树洞" width="min(560px, 94vw)" :close-on-click-modal="false">
      <el-input
        v-model="postContent"
        type="textarea"
        :rows="6"
        maxlength="5000"
        show-word-limit
        placeholder="说点什么吧……（匿名发布，请勿发布违法违规内容）"
      />
      <div class="upload-area">
        <div v-for="(url, idx) in postPreviews" :key="idx" class="upload-item">
          <img :src="url" alt="待上传图片" />
          <button type="button" class="upload-remove" aria-label="移除图片" @click="removeImage(idx)">×</button>
        </div>
        <button
          v-if="postImages.length < MAX_IMAGES"
          type="button"
          class="upload-add"
          :disabled="publishDialog.compressing"
          @click="imageInput?.click()"
        >
          <span>{{ publishDialog.compressing ? '处理中…' : '＋' }}</span>
          <small>图片 {{ postImages.length }}/{{ MAX_IMAGES }}</small>
        </button>
        <input ref="imageInput" type="file" accept="image/*" multiple hidden @change="onImagesChange" />
      </div>
      <p class="upload-tip">图片会在本地压缩后上传（最长边 1280px，JPEG），最多 {{ MAX_IMAGES }} 张。</p>
      <template #footer>
        <el-button @click="publishDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="publishDialog.submitting" @click="submitPost">发布</el-button>
      </template>
    </el-dialog>

    <!-- 详情弹窗 -->
    <el-dialog v-model="detail.visible" title="树洞详情" width="min(640px, 94vw)">
      <div v-loading="detail.loading" class="detail">
        <template v-if="detailPost">
          <div class="card__head">
            <span class="avatar">{{ detailPost.anonAlias.slice(0, 2) }}</span>
            <div class="card__who">
              <strong>{{ detailPost.anonAlias }}</strong>
              <span>{{ relativeTime(detailPost.createdAt) }}</span>
            </div>
          </div>
          <p class="detail__content">{{ detailPost.content }}</p>
          <div v-if="detailPost.images && detailPost.images.length > 0" class="card__images">
            <el-image
              v-for="(url, idx) in detailPost.images"
              :key="idx"
              :src="url"
              :preview-src-list="detailPost.images"
              :initial-index="idx"
              fit="cover"
              class="card__image"
              preview-teleported
            />
          </div>
          <div class="card__actions detail__actions">
            <button class="action" :class="{ 'action--liked': detailPost.liked }" type="button" @click="toggleLike(detailPost)">
              {{ detailPost.liked ? '♥' : '♡' }} {{ detailPost.likeCount }}
            </button>
            <span class="action">💬 {{ detailPost.commentCount }}</span>
          </div>

          <h4 class="detail__title">评论（{{ comments.length }}）</h4>
          <div class="comments">
            <div v-for="c in comments" :key="c.id" class="comment">
              <div class="comment__head">
                <strong>{{ c.anonAlias }}</strong>
                <span v-if="c.replyToAlias" class="comment__reply-to">回复 {{ c.replyToAlias }}</span>
                <span class="comment__time">{{ relativeTime(c.createdAt) }}</span>
              </div>
              <p class="comment__content">{{ c.content }}</p>
              <div class="comment__ops">
                <button type="button" class="link-btn" @click="startReply(c)">回复</button>
                <button v-if="c.mine" type="button" class="link-btn link-btn--danger" @click="deleteComment(c)">删除</button>
              </div>
            </div>
            <p v-if="comments.length === 0" class="empty">还没有评论</p>
          </div>

          <div class="comment-box">
            <div v-if="replyTarget" class="comment-box__reply">
              回复 {{ replyTarget.anonAlias }}
              <button type="button" class="link-btn" @click="replyTarget = null">取消</button>
            </div>
            <div class="comment-box__row">
              <el-input
                ref="commentInputRef"
                v-model="commentDraft"
                type="textarea"
                :autosize="{ minRows: 1, maxRows: 3 }"
                maxlength="1000"
                :placeholder="replyTarget ? `回复 ${replyTarget.anonAlias}` : '写下你的评论…'"
                @keydown.enter.exact.prevent="submitComment"
              />
              <el-button type="primary" :loading="commentSending" @click="submitComment">发送</el-button>
            </div>
          </div>
        </template>
      </div>
    </el-dialog>

    <!-- 举报弹窗 -->
    <el-dialog v-model="reportDialog.visible" title="举报树洞内容" width="min(420px, 92vw)">
      <el-input
        v-model="reportDialog.reason"
        type="textarea"
        :rows="3"
        maxlength="500"
        show-word-limit
        placeholder="请说明举报原因（如辱骂、广告、违法信息等）"
      />
      <template #footer>
        <el-button @click="reportDialog.visible = false">取消</el-button>
        <el-button type="danger" :loading="reportDialog.submitting" @click="submitReport">提交举报</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.container--narrow {
  width: min(100% - 32px, 760px);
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

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.feed {
  display: flex;
  flex-direction: column;
  gap: 12px;
  min-height: 80px;
}

.card {
  padding: 14px 16px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.card__head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.avatar {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  border-radius: 50%;
  background: var(--campus-primary-soft);
  color: var(--campus-primary);
  font-size: 15.6px;
  font-weight: 700;
}

.card__who {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
  flex: 1;
  min-width: 0;
}

.card__who strong {
  font-size: 16.8px;
}

.card__who span {
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.card__content {
  margin: 10px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.7;
  font-size: 18px;
  cursor: pointer;
}

.card__images {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 6px;
  margin-top: 10px;
}

.card__image {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--campus-border);
  cursor: zoom-in;
}

.card__actions {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 12px;
}

.spacer {
  flex: 1;
}

.action {
  padding: 4px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  cursor: pointer;
}

.action:hover {
  background: var(--campus-bg);
  color: var(--campus-text);
}

.action--liked {
  color: #e11d48;
  font-weight: 600;
}

.action--danger {
  color: #dc2626;
}

.action--muted {
  opacity: 0.8;
}

.empty {
  text-align: center;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.pager {
  justify-content: center;
  margin-top: 6px;
}

.upload-area {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 12px;
}

.upload-item {
  position: relative;
  width: 84px;
  height: 84px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--campus-border);
}

.upload-item img {
  width: 100%;
  height: 100%;
  object-fit: cover;
}

.upload-remove {
  position: absolute;
  top: 2px;
  right: 2px;
  width: 20px;
  height: 20px;
  border: none;
  border-radius: 50%;
  background: rgba(0, 0, 0, 0.55);
  color: #fff;
  font-size: 16.8px;
  line-height: 1;
  cursor: pointer;
}

.upload-add {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  width: 84px;
  height: 84px;
  border: 1px dashed var(--campus-border);
  border-radius: 8px;
  background: var(--campus-bg);
  color: var(--campus-text-secondary);
  cursor: pointer;
}

.upload-add span {
  font-size: 24px;
  line-height: 1;
}

.upload-add small {
  font-size: 13.2px;
}

.upload-tip {
  margin: 8px 0 0;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.detail {
  min-height: 120px;
}

.detail__content {
  margin: 10px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.7;
  font-size: 18px;
}

.detail__actions {
  border-bottom: 1px solid var(--campus-border);
  padding-bottom: 10px;
}

.detail__title {
  margin: 14px 0 8px;
  font-size: 16.8px;
}

.comments {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 260px;
  overflow-y: auto;
}

.comment {
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--campus-bg);
}

.comment__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.comment__head strong {
  color: var(--campus-text);
  font-size: 15.6px;
}

.comment__reply-to {
  color: var(--campus-primary);
}

.comment__time {
  margin-left: auto;
}

.comment__content {
  margin: 4px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  font-size: 16.8px;
}

.comment__ops {
  display: flex;
  gap: 10px;
  margin-top: 2px;
}

.link-btn {
  padding: 0;
  border: none;
  background: transparent;
  color: var(--campus-primary);
  font-size: 14.4px;
  cursor: pointer;
}

.link-btn--danger {
  color: #dc2626;
}

.comment-box {
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--campus-border);
}

.comment-box__reply {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.comment-box__row {
  display: flex;
  align-items: flex-end;
  gap: 8px;
}

.comment-box__row .el-textarea {
  flex: 1;
}

@media (max-width: 767px) {
  .container--narrow {
    width: min(100% - 24px, 760px);
  }

  .head {
    align-items: flex-start;
  }
}
</style>
