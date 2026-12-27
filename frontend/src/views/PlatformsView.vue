<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as extras from '@/api/extras'
import { useUserStore } from '@/stores/user'
import { goBack } from '@/utils/navigation'

const router = useRouter()
const userStore = useUserStore()
const items = ref<extras.Platform[]>([])
const loading = ref(false)
const dialog = reactive({ visible: false, saving: false, name: '', description: '', url: '' })

async function load() {
  loading.value = true
  try {
    items.value = await extras.fetchPlatforms()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function backToPrevious() {
  goBack(router, { name: 'library' })
}

function openApply() {
  if (!userStore.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: '/library/platforms' } })
    return
  }
  dialog.name = ''
  dialog.description = ''
  dialog.url = 'https://'
  dialog.visible = true
}

async function submit() {
  if (!dialog.name.trim() || !/^https?:\/\/.+/.test(dialog.url.trim())) {
    ElMessage.warning('请填写平台名称，且链接以 http:// 或 https:// 开头')
    return
  }
  dialog.saving = true
  try {
    await extras.applyPlatform({ name: dialog.name.trim(), description: dialog.description.trim() || undefined, url: dialog.url.trim() })
    ElMessage.success('申请已提交，管理员审核通过后展示')
    dialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交失败')
  } finally {
    dialog.saving = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="container">
      <el-button link type="primary" @click="backToPrevious">‹ 返回上一级</el-button>
      <header class="head">
        <div>
          <h1>学习平台</h1>
          <p>推荐的学习资源平台，欢迎申请添加。</p>
        </div>
        <el-button type="primary" @click="openApply">申请添加</el-button>
      </header>
      <div v-loading="loading" class="grid">
        <article v-for="item in items" :key="item.id" class="card">
          <div>
            <h3>{{ item.name }}</h3>
            <p>{{ item.description || '暂无简介' }}</p>
          </div>
          <el-button type="primary" plain size="small" tag="a" :href="item.url" target="_blank" rel="noopener noreferrer">访问</el-button>
        </article>
        <p v-if="!loading && items.length === 0" class="empty">暂无学习平台</p>
      </div>
    </div>

    <el-dialog v-model="dialog.visible" title="申请添加学习平台" width="min(480px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="平台名称" required><el-input v-model="dialog.name" maxlength="64" /></el-form-item>
        <el-form-item label="访问链接" required><el-input v-model="dialog.url" maxlength="512" placeholder="https://..." /></el-form-item>
        <el-form-item label="简介"><el-input v-model="dialog.description" type="textarea" :rows="3" maxlength="500" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="submit">提交申请</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-end;
  justify-content: space-between;
  gap: 10px;
  margin: 10px 0 16px;
}

.head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.head p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
}

.card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: 10px;
  padding: 16px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
}

.card h3 {
  margin: 0 0 6px;
  font-size: 19.2px;
}

.card p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.empty {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

@media (max-width: 900px) {
  .grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
