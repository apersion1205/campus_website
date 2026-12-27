<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { fetchMyFeedback, submitFeedback } from '@/api/library'
import type { FeedbackView } from '@/api/library'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const TYPE_LABEL: Record<string, string> = { BUG: '缺陷反馈', SUGGESTION: '功能建议', REPORT: '内容举报', OTHER: '其他' }
const STATUS_LABEL: Record<string, string> = {
  PENDING: '待处理',
  PROCESSING: '处理中',
  RESOLVED: '已解决',
  REJECTED: '已驳回',
  CLOSED: '已关闭',
}
const STATUS_TAG: Record<string, 'primary' | 'warning' | 'success' | 'danger' | 'info'> = {
  PENDING: 'warning',
  PROCESSING: 'primary',
  RESOLVED: 'success',
  REJECTED: 'danger',
  CLOSED: 'info',
}

const form = reactive({
  type: (route.query.type as string) || 'BUG',
  title: (route.query.title as string) || '',
  content: '',
  contact: '',
  targetType: (route.query.targetType as string) || undefined,
  targetId: route.query.targetId ? Number(route.query.targetId) : undefined,
})
const submitting = ref(false)
const mine = ref<FeedbackView[]>([])
const mineLoading = ref(false)

async function loadMine(): Promise<void> {
  if (!userStore.isLoggedIn) {
    mine.value = []
    return
  }
  mineLoading.value = true
  try {
    mine.value = await fetchMyFeedback()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '我的反馈加载失败')
  } finally {
    mineLoading.value = false
  }
}

async function submit(): Promise<void> {
  if (!form.title.trim()) {
    ElMessage.warning('请填写反馈标题')
    return
  }
  if (form.content.trim().length < 5) {
    ElMessage.warning('请详细描述问题（至少 5 个字）')
    return
  }
  submitting.value = true
  try {
    await submitFeedback({
      type: form.type,
      title: form.title.trim(),
      content: form.content.trim(),
      targetType: form.targetType || undefined,
      targetId: form.targetId || undefined,
      contact: userStore.isLoggedIn ? undefined : form.contact.trim() || undefined,
    })
    ElMessage.success(userStore.isLoggedIn ? '反馈已提交，处理结果会通过站内信通知你' : '反馈已提交')
    form.title = ''
    form.content = ''
    form.contact = ''
    form.targetType = undefined
    form.targetId = undefined
    if (route.query.targetId || route.query.title) {
      void router.replace({ name: 'feedback' })
    }
    await loadMine()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交失败')
  } finally {
    submitting.value = false
  }
}

onMounted(loadMine)
</script>

<template>
  <div class="page">
    <div class="container container--narrow">
      <header class="head">
        <h1>反馈与举报</h1>
        <p>功能建议、缺陷反馈或内容举报都可以在这里提交；登录用户的处理结果会通过站内信通知。</p>
      </header>

      <section class="panel">
        <h2>提交反馈</h2>
        <el-form label-position="top">
          <el-form-item label="类型">
            <el-radio-group v-model="form.type">
              <el-radio-button v-for="(label, key) in TYPE_LABEL" :key="key" :value="key">{{ label }}</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item label="标题">
            <el-input v-model="form.title" maxlength="128" show-word-limit placeholder="一句话概括问题" />
          </el-form-item>
          <el-form-item label="详细描述">
            <el-input
              v-model="form.content"
              type="textarea"
              :rows="5"
              maxlength="5000"
              show-word-limit
              placeholder="请描述问题现象、复现步骤或举报原因"
            />
          </el-form-item>
          <el-form-item v-if="form.targetType && form.targetId" label="关联内容">
            <el-tag effect="plain">{{ form.targetType }} #{{ form.targetId }}</el-tag>
          </el-form-item>
          <el-form-item v-if="!userStore.isLoggedIn" label="联系方式（选填）">
            <el-input v-model="form.contact" maxlength="64" placeholder="邮箱 / QQ / 微信，方便我们回复你" />
          </el-form-item>
          <el-alert
            v-if="!userStore.isLoggedIn"
            type="info"
            :closable="false"
            show-icon
            title="当前未登录：登录后可在下方查看处理进度与管理员回复。"
            class="login-tip"
          />
          <el-button type="primary" :loading="submitting" @click="submit">提交反馈</el-button>
        </el-form>
      </section>

      <section v-if="userStore.isLoggedIn" v-loading="mineLoading" class="panel">
        <div class="panel__head">
          <h2>我的反馈</h2>
          <el-button size="small" @click="loadMine">刷新</el-button>
        </div>
        <p v-if="!mineLoading && mine.length === 0" class="empty">还没有提交过反馈</p>
        <article v-for="item in mine" :key="item.id" class="fb">
          <div class="fb__head">
            <el-tag size="small" effect="plain">{{ TYPE_LABEL[item.type] || item.type }}</el-tag>
            <el-tag size="small" :type="STATUS_TAG[item.status] || 'info'">{{ STATUS_LABEL[item.status] || item.status }}</el-tag>
            <strong class="fb__title">{{ item.title }}</strong>
            <span class="fb__time">{{ formatDateTime(item.createdAt).slice(0, 16) }}</span>
          </div>
          <p class="fb__content">{{ item.content }}</p>
          <div v-if="item.adminReply" class="fb__reply">
            <strong>管理员回复：</strong>
            <span>{{ item.adminReply }}</span>
            <small v-if="item.handledAt">（{{ formatDateTime(item.handledAt).slice(0, 16) }}）</small>
          </div>
        </article>
      </section>
      <p v-else class="login-hint">
        <router-link :to="{ name: 'login', query: { redirect: route.fullPath } }">登录后查看我的反馈 ›</router-link>
      </p>
    </div>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.container--narrow {
  width: min(100% - 32px, 760px);
}

.head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.head p {
  margin: 0 0 14px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.panel {
  margin-bottom: 14px;
  padding: 16px 18px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.panel h2 {
  margin: 0 0 12px;
  font-size: 19.2px;
}

.panel__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.panel__head h2 {
  margin: 0;
}

.login-tip {
  margin-bottom: 12px;
}

.empty {
  margin: 8px 0;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.fb {
  padding: 12px 0;
  border-top: 1px solid var(--campus-border);
}

.fb:first-of-type {
  border-top: none;
  padding-top: 0;
}

.fb__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
}

.fb__title {
  font-size: 16.8px;
}

.fb__time {
  margin-left: auto;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.fb__content {
  margin: 8px 0 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  font-size: 16.8px;
  line-height: 1.7;
}

.fb__reply {
  margin-top: 8px;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--campus-primary-soft);
  font-size: 15.6px;
  line-height: 1.6;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.fb__reply small {
  color: var(--campus-text-secondary);
}

.login-hint {
  margin: 0;
  text-align: center;
  font-size: 15.6px;
}

.login-hint a {
  color: var(--campus-primary);
}

@media (max-width: 767px) {
  .container--narrow {
    width: min(100% - 24px, 760px);
  }
}
</style>
