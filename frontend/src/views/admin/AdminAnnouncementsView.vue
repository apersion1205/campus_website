<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/adminCommunity'
import type { AnnouncementItem } from '@/api/messages'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const items = ref<AnnouncementItem[]>([])
const total = ref(0)
const page = ref(1)
const size = 10

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await adminApi.fetchAdminAnnouncements(page.value, size)
    items.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

const publishDialog = reactive({
  visible: false,
  saving: false,
  title: '',
  content: '',
  targetCollege: '',
  targetMajor: '',
  important: false,
})

function openPublish(): void {
  publishDialog.title = ''
  publishDialog.content = ''
  publishDialog.targetCollege = ''
  publishDialog.targetMajor = ''
  publishDialog.important = false
  publishDialog.visible = true
}

function audienceText(item: AnnouncementItem): string {
  const parts: string[] = []
  if (item.targetCollege) parts.push(item.targetCollege)
  if (item.targetMajor) parts.push(item.targetMajor)
  return parts.length > 0 ? parts.join(' / ') : '全员'
}

async function submitPublish(): Promise<void> {
  const title = publishDialog.title.trim()
  const content = publishDialog.content.trim()
  if (!title || !content) {
    ElMessage.warning('请填写公告标题和正文')
    return
  }
  publishDialog.saving = true
  try {
    await adminApi.publishAnnouncement({
      title,
      content,
      targetCollege: publishDialog.targetCollege.trim() || undefined,
      targetMajor: publishDialog.targetMajor.trim() || undefined,
      important: publishDialog.important,
    })
    const audience = publishDialog.targetCollege.trim() || publishDialog.targetMajor.trim()
      ? '匹配的学院/专业用户' : '所有用户'
    ElMessage.success(`公告已发布，${audience}将收到未读提醒`)
    publishDialog.visible = false
    page.value = 1
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '发布失败')
  } finally {
    publishDialog.saving = false
  }
}

const viewDialog = reactive({ visible: false, item: null as AnnouncementItem | null })

function openView(item: AnnouncementItem): void {
  viewDialog.item = item
  viewDialog.visible = true
}

async function remove(item: AnnouncementItem): Promise<void> {
  try {
    await ElMessageBox.confirm(`确定删除公告「${item.title}」吗？`, '删除公告', {
      type: 'warning',
      confirmButtonText: '删除',
      cancelButtonText: '取消',
    })
  } catch {
    return
  }
  try {
    await adminApi.deleteAnnouncement(item.id)
    ElMessage.success('已删除')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h2>公告群发</h2>
        <p class="tip">发布后全员收件箱「系统公告」未读 +1，并通过 WebSocket 向在线用户实时广播。</p>
      </div>
      <el-button type="primary" @click="openPublish">发布公告</el-button>
    </div>

    <el-table v-loading="loading" :data="items" empty-text="暂无公告">
      <el-table-column prop="title" label="标题" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <el-tag v-if="row.important" size="small" type="warning" effect="dark" style="margin-right: 6px">重要</el-tag>
          {{ row.title }}
        </template>
      </el-table-column>
      <el-table-column label="面向" width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ audienceText(row) }}</template>
      </el-table-column>
      <el-table-column prop="senderNickname" label="发布人" width="110" />
      <el-table-column label="发布时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="已读 / 总用户" width="130">
        <template #default="{ row }">{{ row.readCount ?? 0 }} / {{ row.totalUsers ?? 0 }}</template>
      </el-table-column>
      <el-table-column label="操作" width="140" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openView(row)">查看</el-button>
          <el-button link type="danger" size="small" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > size"
      v-model:current-page="page"
      :page-size="size"
      :total="total"
      layout="prev, pager, next"
      class="pager"
      @current-change="load"
    />

    <el-dialog v-model="publishDialog.visible" title="发布公告" width="min(560px, 92vw)" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="公告标题">
          <el-input v-model="publishDialog.title" maxlength="128" show-word-limit placeholder="请输入公告标题" />
        </el-form-item>
        <el-form-item label="公告正文">
          <el-input
            v-model="publishDialog.content"
            type="textarea"
            :rows="8"
            maxlength="10000"
            show-word-limit
            placeholder="请输入公告正文（请勿包含敏感词）"
          />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="目标学院（留空表示不限）">
            <el-input v-model="publishDialog.targetCollege" maxlength="64" placeholder="如：计算机与信息工程学院" />
          </el-form-item>
          <el-form-item label="目标专业（留空表示不限）">
            <el-input v-model="publishDialog.targetMajor" maxlength="64" placeholder="如：计算机科学与技术" />
          </el-form-item>
        </div>
        <el-form-item label="重要公告（未读时用户登录后强制弹窗提醒）">
          <el-switch v-model="publishDialog.important" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="publishDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="publishDialog.saving" @click="submitPublish">发布</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="viewDialog.visible" :title="viewDialog.item?.title || '公告详情'" width="min(600px, 92vw)">
      <template v-if="viewDialog.item">
        <p class="view-meta">
          {{ viewDialog.item.senderNickname }} · {{ formatDateTime(viewDialog.item.createdAt) }} · 面向：
          {{ audienceText(viewDialog.item) }}
          <template v-if="viewDialog.item.important"> · 重要公告</template>
          · 已读 {{ viewDialog.item.readCount ?? 0 }} / {{ viewDialog.item.totalUsers ?? 0 }}
        </p>
        <p class="view-content">{{ viewDialog.item.content }}</p>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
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

.pager {
  margin-top: 12px;
  justify-content: center;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.view-meta {
  margin: 0 0 10px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.view-content {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.75;
  font-size: 16.8px;
}
</style>
