<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/admin'
import type { CompetitionType, CompetitionView } from '@/api/calendar'
import { toDateString } from '@/utils/date'

const tab = ref<'competitions' | 'types'>('competitions')
const competitions = ref<CompetitionView[]>([])
const types = ref<CompetitionType[]>([])
const loading = ref(false)

const compDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    title: '',
    typeId: undefined as number | undefined,
    startTime: '',
    endTime: '',
    location: '',
    registerUrl: '',
    description: '',
  },
})

const typeDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: { name: '', color: '#1f5eff', sortOrder: 0, enabled: true },
})

async function loadAll() {
  loading.value = true
  try {
    const [comps, ts] = await Promise.all([adminApi.fetchAdminCompetitions(), adminApi.fetchAdminTypes()])
    competitions.value = comps
    types.value = ts
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

// ---------- 竞赛 ----------

function openCreateComp() {
  const day = toDateString(new Date())
  compDialog.editingId = null
  Object.assign(compDialog.form, {
    title: '',
    typeId: types.value[0]?.id,
    startTime: `${day} 09:00:00`,
    endTime: `${day} 18:00:00`,
    location: '',
    registerUrl: '',
    description: '',
  })
  compDialog.visible = true
}

function openEditComp(row: CompetitionView) {
  compDialog.editingId = row.id
  Object.assign(compDialog.form, {
    title: row.title,
    typeId: row.typeId,
    startTime: row.startTime,
    endTime: row.endTime,
    location: row.location ?? '',
    registerUrl: row.registerUrl ?? '',
    description: row.description ?? '',
  })
  compDialog.visible = true
}

async function submitComp() {
  const f = compDialog.form
  if (!f.title.trim() || !f.typeId) {
    ElMessage.warning('请填写竞赛名称和类型')
    return
  }
  compDialog.saving = true
  try {
    const payload = {
      title: f.title.trim(),
      typeId: f.typeId,
      startTime: f.startTime,
      endTime: f.endTime,
      location: f.location || undefined,
      registerUrl: f.registerUrl.trim() || undefined,
      description: f.description || undefined,
    }
    if (compDialog.editingId) {
      await adminApi.adminUpdateCompetition(compDialog.editingId, payload)
      ElMessage.success('已更新')
    } else {
      await adminApi.adminCreateCompetition(payload)
      ElMessage.success('已发布')
    }
    compDialog.visible = false
    await loadAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    compDialog.saving = false
  }
}

async function removeComp(row: CompetitionView) {
  try {
    await ElMessageBox.confirm(`确定删除竞赛「${row.title}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminApi.adminDeleteCompetition(row.id)
    ElMessage.success('已删除')
    await loadAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

// ---------- 竞赛类型 ----------

function openCreateType() {
  typeDialog.editingId = null
  Object.assign(typeDialog.form, { name: '', color: '#1f5eff', sortOrder: 0, enabled: true })
  typeDialog.visible = true
}

function openEditType(row: CompetitionType) {
  typeDialog.editingId = row.id
  Object.assign(typeDialog.form, {
    name: row.name,
    color: row.color ?? '#1f5eff',
    sortOrder: row.sortOrder ?? 0,
    enabled: row.enabled === 1,
  })
  typeDialog.visible = true
}

async function submitType() {
  if (!typeDialog.form.name.trim()) {
    ElMessage.warning('请填写类型名称')
    return
  }
  typeDialog.saving = true
  try {
    const payload: adminApi.CompetitionTypePayload = {
      name: typeDialog.form.name.trim(),
      color: typeDialog.form.color || undefined,
      sortOrder: typeDialog.form.sortOrder,
      enabled: typeDialog.form.enabled,
    }
    if (typeDialog.editingId) {
      await adminApi.updateType(typeDialog.editingId, payload)
      ElMessage.success('已更新')
    } else {
      await adminApi.createType(payload)
      ElMessage.success('已新增')
    }
    typeDialog.visible = false
    await loadAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    typeDialog.saving = false
  }
}

async function removeType(row: CompetitionType) {
  try {
    await ElMessageBox.confirm(`确定删除竞赛类型「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminApi.deleteType(row.id)
    ElMessage.success('已删除')
    await loadAll()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

onMounted(loadAll)
</script>

<template>
  <div>
    <header class="page-head">
      <h1>竞赛管理</h1>
      <p>直接发布、编辑或删除竞赛，维护竞赛类型（类型为固定集合，由管理员维护）。</p>
    </header>

    <el-tabs v-model="tab">
      <el-tab-pane label="竞赛列表" name="competitions">
        <div class="tab-toolbar">
          <el-button type="primary" @click="openCreateComp">新增竞赛</el-button>
        </div>
        <el-table v-loading="loading" :data="competitions" empty-text="暂无竞赛">
          <el-table-column prop="title" label="竞赛名称" min-width="160" show-overflow-tooltip />
          <el-table-column label="类型" width="130">
            <template #default="{ row }">
              <el-tag v-if="row.typeColor" :style="{ color: row.typeColor, borderColor: row.typeColor }" effect="plain">
                {{ row.typeName }}
              </el-tag>
              <span v-else>{{ row.typeName }}</span>
            </template>
          </el-table-column>
          <el-table-column label="时间" min-width="190">
            <template #default="{ row }">
              <div class="cell-time">{{ row.startTime }}</div>
              <div class="cell-time">~ {{ row.endTime }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="location" label="地点" width="110" show-overflow-tooltip />
          <el-table-column label="来源" width="90">
            <template #default="{ row }">{{ row.source === 'USER' ? '用户申请' : '管理员发布' }}</template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEditComp(row)">编辑</el-button>
              <el-button link type="danger" @click="removeComp(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="竞赛类型" name="types">
        <div class="tab-toolbar">
          <el-button type="primary" @click="openCreateType">新增类型</el-button>
        </div>
        <el-table v-loading="loading" :data="types" empty-text="暂无竞赛类型">
          <el-table-column label="颜色" width="80">
            <template #default="{ row }">
              <span class="color-dot" :style="{ background: row.color || '#94a3b8' }" />
            </template>
          </el-table-column>
          <el-table-column prop="name" label="类型名称" min-width="140" />
          <el-table-column prop="color" label="色值" width="110" />
          <el-table-column prop="sortOrder" label="排序" width="70" />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled === 1 ? 'success' : 'info'" effect="plain">{{ row.enabled === 1 ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openEditType(row)">编辑</el-button>
              <el-button link type="danger" @click="removeType(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>

    <!-- 竞赛弹窗 -->
    <el-dialog v-model="compDialog.visible" :title="compDialog.editingId ? '编辑竞赛' : '新增竞赛'" width="min(560px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="竞赛名称" required><el-input v-model="compDialog.form.title" maxlength="128" /></el-form-item>
        <el-form-item label="竞赛类型" required>
          <el-select v-model="compDialog.form.typeId" style="width: 100%">
            <el-option v-for="t in types" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <div class="form-row">
          <el-form-item label="开始时间" required>
            <el-date-picker v-model="compDialog.form.startTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" />
          </el-form-item>
          <el-form-item label="结束时间" required>
            <el-date-picker v-model="compDialog.form.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" style="width: 100%" />
          </el-form-item>
        </div>
        <div class="form-row">
          <el-form-item label="地点"><el-input v-model="compDialog.form.location" maxlength="128" /></el-form-item>
          <el-form-item label="报名链接"><el-input v-model="compDialog.form.registerUrl" maxlength="512" placeholder="https://..." /></el-form-item>
        </div>
        <el-form-item label="简介"><el-input v-model="compDialog.form.description" type="textarea" :rows="3" maxlength="2000" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="compDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="compDialog.saving" @click="submitComp">保存</el-button>
      </template>
    </el-dialog>

    <!-- 类型弹窗 -->
    <el-dialog v-model="typeDialog.visible" :title="typeDialog.editingId ? '编辑竞赛类型' : '新增竞赛类型'" width="min(460px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="类型名称" required><el-input v-model="typeDialog.form.name" maxlength="32" /></el-form-item>
        <div class="form-row form-row--3">
          <el-form-item label="颜色">
            <el-color-picker v-model="typeDialog.form.color" />
          </el-form-item>
          <el-form-item label="排序"><el-input-number v-model="typeDialog.form.sortOrder" :min="0" :max="999" style="width: 100%" /></el-form-item>
          <el-form-item label="启用"><el-switch v-model="typeDialog.form.enabled" /></el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="typeDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="typeDialog.saving" @click="submitType">保存</el-button>
      </template>
    </el-dialog>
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

.tab-toolbar {
  margin-bottom: 10px;
}

.cell-time {
  font-size: 14.4px;
  line-height: 1.5;
  color: var(--campus-text-secondary);
}

.color-dot {
  display: inline-block;
  width: 14px;
  height: 14px;
  border-radius: 4px;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}

.form-row--3 {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}
</style>
