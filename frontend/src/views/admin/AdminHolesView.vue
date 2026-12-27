<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/adminCommunity'
import type { AdminHoleComment, AdminHolePost } from '@/api/adminCommunity'
import { formatDateTime } from '@/utils/format'

const STATUS_LABEL: Record<string, string> = { PUBLISHED: '已发布', PENDING: '待审核', HIDDEN: '已隐藏' }
const STATUS_TAG: Record<string, 'success' | 'warning' | 'info'> = {
  PUBLISHED: 'success',
  PENDING: 'warning',
  HIDDEN: 'info',
}

// ---------- 列表 ----------
const query = reactive({ status: '', keyword: '', sensitiveOnly: false, page: 1, size: 10 })
const items = ref<AdminHolePost[]>([])
const total = ref(0)
const loading = ref(false)

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await adminApi.fetchAdminHoles({
      status: query.status || undefined,
      keyword: query.keyword.trim() || undefined,
      sensitiveOnly: query.sensitiveOnly || undefined,
      page: query.page,
      size: query.size,
    })
    items.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function search(): void {
  query.page = 1
  void load()
}

async function postAction(row: AdminHolePost, action: 'approve' | 'hide' | 'restore' | 'delete'): Promise<void> {
  if (action === 'delete') {
    try {
      await ElMessageBox.confirm('确定删除这条树洞帖子吗？该操作不可恢复。', '删除帖子', {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      })
    } catch {
      return
    }
  }
  try {
    if (action === 'approve') await adminApi.approveHole(row.id)
    else if (action === 'hide') await adminApi.hideHole(row.id)
    else if (action === 'restore') await adminApi.restoreHole(row.id)
    else await adminApi.deleteHoleAsAdmin(row.id)
    ElMessage.success('操作成功')
    await load()
    if (detailDialog.visible && detailPost.value?.id === row.id) {
      if (action === 'delete') {
        detailDialog.visible = false
      } else {
        await loadDetail(row)
      }
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

// ---------- 详情与评论 ----------
const detailDialog = reactive({ visible: false })
const detailPost = ref<AdminHolePost | null>(null)
const comments = ref<AdminHoleComment[]>([])
const commentsLoading = ref(false)

async function loadComments(postId: number): Promise<void> {
  commentsLoading.value = true
  try {
    comments.value = await adminApi.fetchAdminHoleComments(postId)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '评论加载失败')
  } finally {
    commentsLoading.value = false
  }
}

async function loadDetail(post: AdminHolePost): Promise<void> {
  detailPost.value = post
  await loadComments(post.id)
}

async function openDetail(post: AdminHolePost): Promise<void> {
  detailDialog.visible = true
  await loadDetail(post)
}

async function commentAction(comment: AdminHoleComment, action: 'approve' | 'hide' | 'restore' | 'delete'): Promise<void> {
  if (action === 'delete') {
    try {
      await ElMessageBox.confirm('确定删除这条评论吗？', '删除评论', {
        type: 'warning',
        confirmButtonText: '删除',
        cancelButtonText: '取消',
      })
    } catch {
      return
    }
  }
  try {
    if (action === 'approve') await adminApi.approveHoleComment(comment.id)
    else if (action === 'hide') await adminApi.hideHoleComment(comment.id)
    else if (action === 'restore') await adminApi.restoreHoleComment(comment.id)
    else await adminApi.deleteHoleCommentAsAdmin(comment.id)
    ElMessage.success('操作成功')
    await load()
    if (detailPost.value) {
      await loadComments(detailPost.value.id)
      const refreshed = items.value.find((p) => p.id === detailPost.value?.id)
      if (refreshed) {
        detailPost.value = refreshed
      }
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

// ---------- 禁言 ----------
const muteDialog = reactive({
  visible: false,
  saving: false,
  userId: 0,
  nickname: '',
  studentNo: '',
  minutes: 60,
})

function openMute(userId: number, nickname: string, studentNo?: string): void {
  muteDialog.userId = userId
  muteDialog.nickname = nickname
  muteDialog.studentNo = studentNo || ''
  muteDialog.minutes = 60
  muteDialog.visible = true
}

async function submitMute(): Promise<void> {
  if (!muteDialog.minutes || muteDialog.minutes < 1) {
    ElMessage.warning('请输入禁言时长（分钟）')
    return
  }
  muteDialog.saving = true
  try {
    const result = await adminApi.muteUser(muteDialog.userId, muteDialog.minutes)
    ElMessage.success(`已禁言至 ${result.mutedUntil}`)
    muteDialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '禁言失败')
  } finally {
    muteDialog.saving = false
  }
}

async function unmute(): Promise<void> {
  muteDialog.saving = true
  try {
    await adminApi.unmuteUser(muteDialog.userId)
    ElMessage.success('已解除禁言')
    muteDialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  } finally {
    muteDialog.saving = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h2>树洞管理</h2>
        <p class="tip">前台匿名展示，后台可查看真实作者用于违规追溯；命中敏感词的内容自动进入待审核。</p>
      </div>
    </div>

    <div class="filters">
      <el-select v-model="query.status" style="width: 130px" @change="search">
        <el-option label="全部状态" value="" />
        <el-option label="待审核" value="PENDING" />
        <el-option label="已发布" value="PUBLISHED" />
        <el-option label="已隐藏" value="HIDDEN" />
      </el-select>
      <el-input v-model="query.keyword" placeholder="搜索内容关键词" style="width: 200px" clearable @keyup.enter="search" />
      <el-checkbox v-model="query.sensitiveOnly" @change="search">仅命中敏感词</el-checkbox>
      <el-button @click="search">查询</el-button>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="items" empty-text="暂无树洞内容">
      <el-table-column prop="content" label="内容" min-width="220" show-overflow-tooltip />
      <el-table-column label="真实作者" width="160">
        <template #default="{ row }">
          <div class="author">
            <strong>{{ row.authorNickname }}</strong>
            <small>{{ row.authorStudentNo || '无学号' }}</small>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="anonAlias" label="匿名标识" width="120" />
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="STATUS_TAG[row.status] || 'info'" size="small">{{ STATUS_LABEL[row.status] || row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="敏感词" width="80">
        <template #default="{ row }">
          <el-tag v-if="row.sensitiveHit" type="danger" size="small" effect="dark">命中</el-tag>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="赞 / 评" width="80">
        <template #default="{ row }">{{ row.likeCount }} / {{ row.commentCount }}</template>
      </el-table-column>
      <el-table-column label="发布时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="260" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openDetail(row)">详情/评论</el-button>
          <el-button v-if="row.status === 'PENDING'" link type="success" size="small" @click="postAction(row, 'approve')">通过</el-button>
          <el-button v-if="row.status !== 'HIDDEN'" link type="warning" size="small" @click="postAction(row, 'hide')">隐藏</el-button>
          <el-button v-if="row.status === 'HIDDEN'" link type="primary" size="small" @click="postAction(row, 'restore')">恢复</el-button>
          <el-button link type="danger" size="small" @click="postAction(row, 'delete')">删除</el-button>
          <el-button link type="warning" size="small" @click="openMute(row.authorId, row.authorNickname, row.authorStudentNo)">禁言</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > query.size"
      v-model:current-page="query.page"
      :page-size="query.size"
      :total="total"
      layout="prev, pager, next"
      class="pager"
      @current-change="load"
    />

    <!-- 详情弹窗 -->
    <el-dialog v-model="detailDialog.visible" title="树洞详情与评论" width="min(680px, 94vw)">
      <div v-if="detailPost" class="detail">
        <div class="detail__post">
          <div class="detail__meta">
            <el-tag :type="STATUS_TAG[detailPost.status] || 'info'" size="small">{{ STATUS_LABEL[detailPost.status] || detailPost.status }}</el-tag>
            <el-tag v-if="detailPost.sensitiveHit" type="danger" size="small" effect="dark">命中敏感词</el-tag>
            <span>{{ detailPost.anonAlias }} · {{ formatDateTime(detailPost.createdAt) }}</span>
          </div>
          <p class="detail__author">
            真实作者：{{ detailPost.authorNickname }}（{{ detailPost.authorStudentNo || '无学号' }}，ID {{ detailPost.authorId }}）
            赞 {{ detailPost.likeCount }} · 评论 {{ detailPost.commentCount }}
          </p>
          <p class="detail__content">{{ detailPost.content }}</p>
          <div v-if="detailPost.images && detailPost.images.length > 0" class="detail__images">
            <el-image
              v-for="(url, idx) in detailPost.images"
              :key="idx"
              :src="url"
              :preview-src-list="detailPost.images"
              :initial-index="idx"
              fit="cover"
              class="detail__image"
              preview-teleported
            />
          </div>
          <div class="detail__ops">
            <el-button v-if="detailPost.status === 'PENDING'" type="success" size="small" @click="postAction(detailPost, 'approve')">通过发布</el-button>
            <el-button v-if="detailPost.status !== 'HIDDEN'" type="warning" size="small" @click="postAction(detailPost, 'hide')">隐藏</el-button>
            <el-button v-if="detailPost.status === 'HIDDEN'" type="primary" size="small" @click="postAction(detailPost, 'restore')">恢复</el-button>
            <el-button type="danger" size="small" plain @click="postAction(detailPost, 'delete')">删除帖子</el-button>
            <el-button type="warning" size="small" plain @click="openMute(detailPost.authorId, detailPost.authorNickname, detailPost.authorStudentNo)">
              禁言作者
            </el-button>
          </div>
        </div>

        <h4 class="detail__title">全部评论（含待审核 / 已隐藏）</h4>
        <div v-loading="commentsLoading" class="detail__comments">
          <div v-for="c in comments" :key="c.id" class="comment" :class="{ 'comment--dim': c.status !== 'PUBLISHED' }">
            <div class="comment__meta">
              <el-tag :type="STATUS_TAG[c.status] || 'info'" size="small">{{ STATUS_LABEL[c.status] || c.status }}</el-tag>
              <el-tag v-if="c.sensitiveHit" type="danger" size="small" effect="dark">敏感词</el-tag>
              <span>{{ c.anonAlias }}</span>
              <span class="comment__author">{{ c.authorNickname }}（{{ c.authorStudentNo || '无学号' }}）</span>
              <span class="comment__time">{{ formatDateTime(c.createdAt) }}</span>
            </div>
            <p class="comment__content">
              <span v-if="c.parentId" class="comment__reply">回复 #{{ c.parentId }}：</span>{{ c.content }}
            </p>
            <div class="comment__ops">
              <el-button v-if="c.status === 'PENDING'" link type="success" size="small" @click="commentAction(c, 'approve')">通过</el-button>
              <el-button v-if="c.status !== 'HIDDEN'" link type="warning" size="small" @click="commentAction(c, 'hide')">隐藏</el-button>
              <el-button v-if="c.status === 'HIDDEN'" link type="primary" size="small" @click="commentAction(c, 'restore')">恢复</el-button>
              <el-button link type="danger" size="small" @click="commentAction(c, 'delete')">删除</el-button>
              <el-button link type="warning" size="small" @click="openMute(c.authorId, c.authorNickname, c.authorStudentNo)">禁言作者</el-button>
            </div>
          </div>
          <p v-if="!commentsLoading && comments.length === 0" class="muted">暂无评论</p>
        </div>
      </div>
    </el-dialog>

    <!-- 禁言弹窗 -->
    <el-dialog v-model="muteDialog.visible" title="禁言用户" width="min(420px, 92vw)">
      <p class="mute-target">
        用户：<strong>{{ muteDialog.nickname }}</strong>
        <span v-if="muteDialog.studentNo">（{{ muteDialog.studentNo }}）</span>
      </p>
      <el-form label-position="top">
        <el-form-item label="禁言时长（分钟）">
          <el-input-number v-model="muteDialog.minutes" :min="1" :max="43200" />
        </el-form-item>
      </el-form>
      <div class="mute-presets">
        <el-button size="small" @click="muteDialog.minutes = 60">1 小时</el-button>
        <el-button size="small" @click="muteDialog.minutes = 1440">1 天</el-button>
        <el-button size="small" @click="muteDialog.minutes = 10080">7 天</el-button>
        <el-button size="small" @click="muteDialog.minutes = 43200">30 天</el-button>
      </div>
      <p class="muted">禁言期间该用户无法发布树洞和评论，登录与浏览不受影响。</p>
      <template #footer>
        <el-button type="danger" plain :loading="muteDialog.saving" @click="unmute">解除禁言</el-button>
        <span style="flex: 1" />
        <el-button @click="muteDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="muteDialog.saving" @click="submitMute">确定禁言</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  margin-bottom: 14px;
}

.head h2 {
  margin: 0 0 4px;
  font-size: 21.6px;
}

.tip {
  margin: 0;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.author {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.author small {
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.muted {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.pager {
  margin-top: 12px;
  justify-content: center;
}

.detail__post {
  padding-bottom: 12px;
  border-bottom: 1px solid var(--campus-border);
}

.detail__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.detail__author {
  margin: 8px 0 0;
  font-size: 14.4px;
  color: #b45309;
}

.detail__content {
  margin: 8px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.7;
  font-size: 16.8px;
}

.detail__images {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
  margin-top: 10px;
}

.detail__image {
  width: 100%;
  aspect-ratio: 1 / 1;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--campus-border);
}

.detail__ops {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 12px;
}

.detail__title {
  margin: 14px 0 8px;
  font-size: 16.8px;
}

.detail__comments {
  display: flex;
  flex-direction: column;
  gap: 8px;
  max-height: 300px;
  overflow-y: auto;
  min-height: 60px;
}

.comment {
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--campus-bg);
}

.comment--dim {
  opacity: 0.75;
}

.comment__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.comment__author {
  color: #b45309;
}

.comment__time {
  margin-left: auto;
}

.comment__content {
  margin: 4px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  font-size: 15.6px;
}

.comment__reply {
  color: var(--campus-primary);
}

.comment__ops {
  display: flex;
  flex-wrap: wrap;
  gap: 2px;
  margin-top: 2px;
}

.mute-target {
  margin: 0 0 10px;
  font-size: 16.8px;
}

.mute-presets {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-bottom: 8px;
}

.mute-presets .el-button {
  margin-left: 0;
}
</style>
