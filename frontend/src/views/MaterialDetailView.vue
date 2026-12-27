<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import DOMPurify from 'dompurify'
import MarkdownIt from 'markdown-it'

import * as lib from '@/api/library'
import type { MaterialDetail } from '@/api/library'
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

const rendered = computed(() => DOMPurify.sanitize(md.render(detail.value?.contentMd || '')))

const reportDialog = reactive({
  visible: false,
  saving: false,
  title: '',
  content: '',
  contact: '',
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

async function onRate(score: number) {
  if (!detail.value) return
  try {
    await lib.rateMaterial(detail.value.id, score)
    ElMessage.success(`已评分 ${score} 星`)
    await load()
    myScore.value = score
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评分失败')
    myScore.value = detail.value.myRating ?? 0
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
    const created = await lib.addComment(detail.value.id, commentText.value.trim())
    if (created?.status === 'PENDING') {
      ElMessage.success('评论已提交，审核通过后展示')
    } else {
      ElMessage.success('评论发表成功')
    }
    commentText.value = ''
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评论失败')
  } finally {
    submitting.value = false
  }
}

function openReport() {
  reportDialog.title = `举报资料：${detail.value?.title ?? ''}`.slice(0, 128)
  reportDialog.content = ''
  reportDialog.contact = ''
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
      targetType: 'MATERIAL',
      targetId: detail.value.id,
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
                <span v-else>上传者 {{ detail.uploaderNickname }}</span>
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
          </div>
          <div class="rating__action">
            <template v-if="userStore.isLoggedIn">
              <span>我的评分：</span>
              <el-rate v-model="myScore" @change="onRate" />
            </template>
            <span v-else class="rating__hint">
              <el-button link type="primary" @click="requireLogin()">登录</el-button>后可评分
            </span>
          </div>
        </section>

        <section class="card comments">
          <h2>评论（{{ detail.comments.length }}）</h2>
          <p v-if="detail.comments.length === 0" class="empty-tip">暂无评论，来发表第一条吧。</p>
          <ul v-else class="comment-list">
            <li v-for="comment in detail.comments" :key="comment.id" class="comment-item">
              <div class="comment-item__head">
                <strong>{{ comment.nickname }}</strong>
                <span>{{ comment.createdAt }}</span>
              </div>
              <p>{{ comment.content }}</p>
            </li>
          </ul>
          <div v-if="userStore.isLoggedIn" class="comment-form">
            <el-input v-model="commentText" type="textarea" :rows="3" maxlength="1000" show-word-limit placeholder="写下你的评论（命中敏感词的内容需审核后展示）" />
            <el-button type="primary" :loading="submitting" @click="submitComment">发表评论</el-button>
          </div>
          <p v-else class="empty-tip">
            <el-button link type="primary" @click="requireLogin()">登录</el-button>后参与评论与评分
          </p>
        </section>
      </template>
      <el-skeleton v-else :rows="8" animated />
    </div>

    <el-dialog v-model="reportDialog.visible" title="举报资料" width="min(480px, 92vw)">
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

.rating__action {
  display: flex;
  align-items: center;
  gap: 6px;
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
  gap: 10px;
}

.comment-item {
  padding: 10px 12px;
  border-radius: 8px;
  background: var(--campus-bg);
}

.comment-item__head {
  display: flex;
  justify-content: space-between;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  margin-bottom: 4px;
}

.comment-item__head strong {
  color: var(--campus-text);
  font-size: 15.6px;
}

.comment-item p {
  margin: 0;
  font-size: 16.8px;
  white-space: pre-wrap;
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

.empty-tip {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  margin: 6px 0;
}
</style>
