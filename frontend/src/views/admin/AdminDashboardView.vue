<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { fetchDashboard } from '@/api/adminSystem'
import type { DashboardStats } from '@/api/adminSystem'

const router = useRouter()
const stats = ref<DashboardStats | null>(null)
const loading = ref(false)

async function load(): Promise<void> {
  loading.value = true
  try {
    stats.value = await fetchDashboard()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '仪表盘加载失败')
  } finally {
    loading.value = false
  }
}

interface PendingCard {
  key: keyof DashboardStats
  label: string
  routeName: string
  hint: string
}

const pendingCards: PendingCard[] = [
  { key: 'pendingMaterials', label: '待审核资料', routeName: 'admin-library', hint: '课程资料 / 资源分享' },
  { key: 'pendingComments', label: '待审核评论', routeName: 'admin-library', hint: '资料评论（含敏感词命中）' },
  { key: 'pendingCompetitionApplications', label: '待审核竞赛申请', routeName: 'admin-competition-applications', hint: '用户提交的竞赛' },
  { key: 'pendingNotices', label: '待审核通知公告', routeName: 'admin-notices', hint: '爬取通知待发布' },
  { key: 'pendingPlatforms', label: '待审核学习平台', routeName: 'admin-notices', hint: '用户申请添加的平台' },
  { key: 'pendingFeedback', label: '待处理反馈举报', routeName: 'admin-library', hint: '缺陷 / 建议 / 举报' },
  { key: 'pendingHoles', label: '待审核树洞帖子', routeName: 'admin-holes', hint: '命中敏感词自动待审' },
  { key: 'pendingHoleComments', label: '待审核树洞评论', routeName: 'admin-holes', hint: '命中敏感词自动待审' },
]

function go(routeName: string): void {
  void router.push({ name: routeName })
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="dashboard">
    <div class="head">
      <div>
        <h2>仪表盘</h2>
        <p class="tip">各内容模块待审核数量与站点数据概览。</p>
      </div>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <template v-if="stats">
      <div class="totals">
        <div class="total">
          <span class="total__value">{{ stats.userCount }}</span>
          <span class="total__label">注册用户</span>
          <small>今日新增 {{ stats.todayNewUsers }}</small>
        </div>
        <div class="total">
          <span class="total__value">{{ stats.totalMaterials }}</span>
          <span class="total__label">资料总数</span>
          <small>含课程资料与资源分享</small>
        </div>
        <div class="total">
          <span class="total__value">{{ stats.totalHoles }}</span>
          <span class="total__label">树洞帖子</span>
          <small>未删除的帖子总数</small>
        </div>
        <div class="total">
          <span class="total__value">{{ stats.totalNotices }}</span>
          <span class="total__label">通知公告</span>
          <small>爬取与手动发布</small>
        </div>
        <div class="total">
          <span class="total__value">{{ stats.totalFeedback }}</span>
          <span class="total__label">反馈与举报</span>
          <small>累计提交量</small>
        </div>
      </div>

      <h3 class="section-title">待审核队列</h3>
      <div class="pending-grid">
        <button v-for="card in pendingCards" :key="card.key" class="pending" type="button" @click="go(card.routeName)">
          <span class="pending__value" :class="{ 'pending__value--zero': stats[card.key] === 0 }">{{ stats[card.key] }}</span>
          <span class="pending__label">{{ card.label }}</span>
          <small>{{ card.hint }}</small>
        </button>
      </div>
    </template>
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

.totals {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(150px, 1fr));
  gap: 10px;
  margin-bottom: 18px;
}

.total {
  display: flex;
  flex-direction: column;
  padding: 14px 16px;
  border-radius: 10px;
  background: var(--campus-bg);
  border: 1px solid var(--campus-border);
}

.total__value {
  font-size: 31.2px;
  font-weight: 700;
  color: var(--campus-primary);
  line-height: 1.2;
}

.total__label {
  margin-top: 2px;
  font-size: 15.6px;
  font-weight: 600;
}

.total small {
  margin-top: 2px;
  font-size: 13.2px;
  color: var(--campus-text-secondary);
}

.section-title {
  margin: 0 0 10px;
  font-size: 18px;
}

.pending-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(190px, 1fr));
  gap: 10px;
}

.pending {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  padding: 14px 16px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  background: var(--campus-surface);
  text-align: left;
  cursor: pointer;
  font: inherit;
  color: inherit;
}

.pending:hover {
  border-color: var(--campus-primary);
  background: var(--campus-primary-soft);
}

.pending__value {
  font-size: 28.8px;
  font-weight: 700;
  color: #dc2626;
  line-height: 1.2;
}

.pending__value--zero {
  color: var(--campus-text-secondary);
}

.pending__label {
  font-size: 16.8px;
  font-weight: 600;
}

.pending small {
  font-size: 13.2px;
  color: var(--campus-text-secondary);
}
</style>
