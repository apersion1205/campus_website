<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/admin'
import type { CompetitionApplication } from '@/api/calendar'

const STATUS_LABEL: Record<string, string> = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' }
const STATUS_TYPE: Record<string, 'warning' | 'success' | 'danger'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
}

const status = ref('PENDING')
const items = ref<CompetitionApplication[]>([])
const loading = ref(false)

async function load() {
  loading.value = true
  try {
    items.value = await adminApi.fetchAdminApplications(status.value || undefined)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

async function askRemark(title: string, confirmText: string): Promise<string | null> {
  try {
    const result = await ElMessageBox.prompt('审核意见（可选）', title, {
      confirmButtonText: confirmText,
      cancelButtonText: '取消',
      inputPlaceholder: '可留空',
      inputValidator: () => true,
    })
    return result.value ?? ''
  } catch {
    return null
  }
}

async function approve(row: CompetitionApplication) {
  const remark = await askRemark(`批准「${row.title}」`, '批准')
  if (remark === null) return
  try {
    await adminApi.approveApplication(row.id, remark.trim() || undefined)
    ElMessage.success('已批准，竞赛已生成并展示在竞赛日历')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

async function reject(row: CompetitionApplication) {
  const remark = await askRemark(`驳回「${row.title}」`, '驳回')
  if (remark === null) return
  try {
    await adminApi.rejectApplication(row.id, remark.trim() || undefined)
    ElMessage.success('已驳回')
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

onMounted(load)
</script>

<template>
  <div>
    <header class="page-head">
      <h1>竞赛申请审核</h1>
      <p>审核用户提交的竞赛申请：批准后自动生成已发布竞赛并展示在竞赛日历。</p>
    </header>

    <div class="filter-row">
      <span>状态</span>
      <el-select v-model="status" style="width: 140px" @change="load">
        <el-option label="待审核" value="PENDING" />
        <el-option label="已通过" value="APPROVED" />
        <el-option label="已驳回" value="REJECTED" />
        <el-option label="全部" value="" />
      </el-select>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="items" empty-text="暂无竞赛申请">
      <el-table-column prop="title" label="竞赛名称" min-width="160" show-overflow-tooltip />
      <el-table-column label="类型" width="110">
        <template #default="{ row }">
          <el-tag v-if="row.typeColor" :style="{ color: row.typeColor, borderColor: row.typeColor }" effect="plain">
            {{ row.typeName }}
          </el-tag>
          <span v-else>{{ row.typeName }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="applicantNickname" label="申请人" width="110" />
      <el-table-column label="竞赛时间" min-width="190">
        <template #default="{ row }">
          <div class="cell-time">{{ row.startTime }}</div>
          <div class="cell-time">~ {{ row.endTime }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="location" label="地点" width="100" show-overflow-tooltip />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="STATUS_TYPE[row.status] ?? 'info'" effect="plain">{{ STATUS_LABEL[row.status] ?? row.status }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="reviewRemark" label="审核意见" min-width="120" show-overflow-tooltip />
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 'PENDING'">
            <el-button link type="success" @click="approve(row)">批准</el-button>
            <el-button link type="danger" @click="reject(row)">驳回</el-button>
          </template>
          <span v-else class="cell-time">已处理</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>

<style scoped>
.page-head h1 {
  margin: 0 0 4px;
  font-size: 24px;
}

.page-head p {
  margin: 0 0 12px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.cell-time {
  font-size: 14.4px;
  line-height: 1.5;
  color: var(--campus-text-secondary);
}
</style>
