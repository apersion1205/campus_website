<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/admin'
import type { SchoolCalendarItem } from '@/api/calendar'
import { expandDateRange } from '@/utils/date'

const today = new Date()
const range = reactive({
  start: `${today.getFullYear()}-01-01`,
  end: `${today.getFullYear() + 1}-12-31`,
})
const items = ref<SchoolCalendarItem[]>([])
const loading = ref(false)

const batch = reactive({
  startDate: '',
  endDate: '',
  dayType: 'HOLIDAY' as 'HOLIDAY' | 'WORKDAY',
  name: '',
  remark: '',
  saving: false,
})

async function load() {
  loading.value = true
  try {
    items.value = await adminApi.fetchAdminHolidays(range.start, range.end)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载校历失败')
  } finally {
    loading.value = false
  }
}

async function submitBatch() {
  const dates = expandDateRange(batch.startDate, batch.endDate)
  if (dates.length === 0) {
    ElMessage.warning('请选择正确的开始与结束日期')
    return
  }
  batch.saving = true
  try {
    const count = await adminApi.batchHolidays(
      dates.map((date) => ({
        date,
        dayType: batch.dayType,
        name: batch.name.trim() || undefined,
        remark: batch.remark.trim() || undefined,
      })),
    )
    ElMessage.success(`已保存 ${count} 天`)
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    batch.saving = false
  }
}

async function removeItem(item: SchoolCalendarItem) {
  try {
    await ElMessageBox.confirm(`确定删除 ${item.date} 的标记吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminApi.deleteHoliday(item.id)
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
    <header class="page-head">
      <h1>校历管理</h1>
      <p>维护假期与调休工作日，所有日历视图按此着色。</p>
    </header>

    <el-form label-position="top" class="batch-form" @submit.prevent>
      <div class="grid-5">
        <el-form-item label="开始日期"><el-date-picker v-model="batch.startDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="结束日期"><el-date-picker v-model="batch.endDate" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="类型">
          <el-select v-model="batch.dayType" style="width: 100%">
            <el-option label="假期" value="HOLIDAY" />
            <el-option label="调休工作日" value="WORKDAY" />
          </el-select>
        </el-form-item>
        <el-form-item label="名称"><el-input v-model="batch.name" maxlength="64" placeholder="如：元旦、寒假" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="batch.remark" maxlength="255" /></el-form-item>
      </div>
      <div class="batch-form__foot">
        <el-button type="primary" :loading="batch.saving" @click="submitBatch">批量保存（按日期覆盖）</el-button>
        <span class="batch-form__hint">将把所选日期区间内的每一天保存为指定类型</span>
      </div>
    </el-form>

    <div class="filter-row">
      <el-date-picker v-model="range.start" type="date" value-format="YYYY-MM-DD" placeholder="查询开始" />
      <span>至</span>
      <el-date-picker v-model="range.end" type="date" value-format="YYYY-MM-DD" placeholder="查询结束" />
      <el-button @click="load">查询</el-button>
    </div>

    <el-table v-loading="loading" :data="items" empty-text="该范围内暂无校历记录" max-height="460">
      <el-table-column prop="date" label="日期" width="120" />
      <el-table-column label="类型" width="110">
        <template #default="{ row }">
          <el-tag :type="row.dayType === 'HOLIDAY' ? 'danger' : 'warning'" effect="plain">
            {{ row.dayType === 'HOLIDAY' ? '假期' : '调休工作日' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="name" label="名称" min-width="120" />
      <el-table-column prop="remark" label="备注" min-width="140" />
      <el-table-column label="操作" width="90" fixed="right">
        <template #default="{ row }">
          <el-button link type="danger" @click="removeItem(row)">删除</el-button>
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
  margin: 0 0 16px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.batch-form {
  padding: 14px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  background: var(--campus-bg);
  margin-bottom: 16px;
}

.grid-5 {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 10px;
}

.batch-form__foot {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 10px;
}

.batch-form__hint {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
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

@media (max-width: 900px) {
  .grid-5 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
