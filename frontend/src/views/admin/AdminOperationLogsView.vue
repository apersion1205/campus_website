<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { fetchOperationLogs } from '@/api/adminSystem'
import type { OperationLogView } from '@/api/adminSystem'
import { formatDateTime } from '@/utils/format'

const query = reactive({ page: 1, size: 20 })
const logs = ref<OperationLogView[]>([])
const total = ref(0)
const loading = ref(false)

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await fetchOperationLogs({ page: query.page, size: query.size })
    logs.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h2>操作日志</h2>
        <p class="tip">记录管理后台的写操作（POST/PUT/DELETE/PATCH）：操作人、动作、对象、IP 与时间。</p>
      </div>
      <el-button size="small" @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="logs" empty-text="暂无操作日志">
      <el-table-column label="时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createdAt) }}</template>
      </el-table-column>
      <el-table-column label="操作人" width="130">
        <template #default="{ row }">
          <div class="operator">
            <strong>{{ row.operatorName || '未知' }}</strong>
            <small>ID {{ row.operatorId ?? '-' }}</small>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作" min-width="260" show-overflow-tooltip />
      <el-table-column label="对象" width="130">
        <template #default="{ row }">
          <span v-if="row.targetType">{{ row.targetType }}<template v-if="row.targetId"> #{{ row.targetId }}</template></span>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="detail" label="详情" min-width="220" show-overflow-tooltip />
      <el-table-column prop="ip" label="IP" width="130">
        <template #default="{ row }">{{ row.ip || '-' }}</template>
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

.operator {
  display: flex;
  flex-direction: column;
  line-height: 1.3;
}

.operator small {
  font-size: 13.2px;
  color: var(--campus-text-secondary);
}

.muted {
  color: var(--campus-text-secondary);
}

.pager {
  margin-top: 12px;
  justify-content: center;
}
</style>
