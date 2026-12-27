<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminApi from '@/api/admin'
import type { ServiceCategory, ServiceLink } from '@/api/portal'

const CATEGORY_LABEL: Record<ServiceCategory, string> = { CAMPUS: '校园服务', TOOL: '实用工具', DEV: '开发工具' }

const items = ref<ServiceLink[]>([])
const loading = ref(false)

const dialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    name: '',
    description: '',
    url: '',
    iconUrl: '',
    category: 'CAMPUS' as ServiceCategory,
    sortOrder: 0,
    enabled: true,
  },
})

async function load() {
  loading.value = true
  try {
    items.value = await adminApi.fetchAdminServices()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.editingId = null
  Object.assign(dialog.form, { name: '', description: '', url: 'https://', iconUrl: '', category: 'CAMPUS', sortOrder: 0, enabled: true })
  dialog.visible = true
}

function openEdit(row: ServiceLink) {
  dialog.editingId = row.id
  Object.assign(dialog.form, {
    name: row.name,
    description: row.description ?? '',
    url: row.url,
    iconUrl: row.iconUrl ?? '',
    category: row.category,
    sortOrder: row.sortOrder ?? 0,
    enabled: row.enabled === 1,
  })
  dialog.visible = true
}

async function submit() {
  if (!dialog.form.name.trim() || !/^https?:\/\/.+/.test(dialog.form.url.trim())) {
    ElMessage.warning('请填写名称，且链接以 http:// 或 https:// 开头')
    return
  }
  dialog.saving = true
  try {
    const payload: adminApi.ServiceLinkPayload = {
      name: dialog.form.name.trim(),
      description: dialog.form.description.trim() || undefined,
      url: dialog.form.url.trim(),
      iconUrl: dialog.form.iconUrl.trim() || undefined,
      category: dialog.form.category,
      sortOrder: dialog.form.sortOrder,
      enabled: dialog.form.enabled,
    }
    if (dialog.editingId) {
      await adminApi.updateService(dialog.editingId, payload)
      ElMessage.success('已更新')
    } else {
      await adminApi.createService(payload)
      ElMessage.success('已新增')
    }
    dialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    dialog.saving = false
  }
}

async function remove(row: ServiceLink) {
  try {
    await ElMessageBox.confirm(`确定删除服务入口「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminApi.deleteService(row.id)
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
      <div>
        <h1>服务入口管理</h1>
        <p>维护主页"常用服务"聚合矩阵中的入口，停用后主页不展示。</p>
      </div>
      <el-button type="primary" @click="openCreate">新增服务</el-button>
    </header>

    <el-table v-loading="loading" :data="items" empty-text="暂无服务入口">
      <el-table-column prop="name" label="名称" width="130" />
      <el-table-column label="分类" width="100">
        <template #default="{ row }">{{ CATEGORY_LABEL[row.category as ServiceCategory] ?? row.category }}</template>
      </el-table-column>
      <el-table-column prop="url" label="链接" min-width="220" show-overflow-tooltip />
      <el-table-column prop="description" label="描述" min-width="160" show-overflow-tooltip />
      <el-table-column prop="sortOrder" label="排序" width="70" />
      <el-table-column label="状态" width="80">
        <template #default="{ row }">
          <el-tag :type="row.enabled === 1 ? 'success' : 'info'" effect="plain">{{ row.enabled === 1 ? '启用' : '停用' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="120" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
          <el-button link type="danger" @click="remove(row)">删除</el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialog.visible" :title="dialog.editingId ? '编辑服务入口' : '新增服务入口'" width="min(560px, 92vw)">
      <el-form label-position="top">
        <div class="form-row">
          <el-form-item label="名称" required><el-input v-model="dialog.form.name" maxlength="64" /></el-form-item>
          <el-form-item label="分类">
            <el-select v-model="dialog.form.category" style="width: 100%">
              <el-option v-for="(label, key) in CATEGORY_LABEL" :key="key" :label="label" :value="key" />
            </el-select>
          </el-form-item>
        </div>
        <el-form-item label="链接" required><el-input v-model="dialog.form.url" maxlength="512" placeholder="https://..." /></el-form-item>
        <el-form-item label="描述"><el-input v-model="dialog.form.description" maxlength="255" /></el-form-item>
        <div class="form-row form-row--3">
          <el-form-item label="图标地址"><el-input v-model="dialog.form.iconUrl" maxlength="512" /></el-form-item>
          <el-form-item label="排序"><el-input-number v-model="dialog.form.sortOrder" :min="0" :max="999" style="width: 100%" /></el-form-item>
          <el-form-item label="启用"><el-switch v-model="dialog.form.enabled" /></el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="submit">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 14px;
}

.page-head h1 {
  margin: 0 0 4px;
  font-size: 24px;
}

.page-head p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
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
