<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as lib from '@/api/library'
import type { CourseDetail } from '@/api/library'
import UploadMaterialDialog from '@/components/UploadMaterialDialog.vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const detail = ref<CourseDetail | null>(null)
const loading = ref(false)
const sort = ref<'latest' | 'rating'>('latest')
const uploadVisible = ref(false)

async function load() {
  loading.value = true
  try {
    detail.value = await lib.fetchCourseDetail(Number(route.params.id), sort.value)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载课程失败')
    detail.value = null
  } finally {
    loading.value = false
  }
}

function openUpload() {
  if (!userStore.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: route.fullPath } })
    return
  }
  uploadVisible.value = true
}

function goMaterial(id: number) {
  router.push({ name: 'material-detail', params: { id } })
}

onMounted(load)
watch(sort, load)
</script>

<template>
  <div class="detail-page">
    <div class="container">
      <el-button link type="primary" class="back" @click="router.push({ name: 'library' })">‹ 返回课程资料库</el-button>

      <template v-if="detail">
        <header class="course-head">
          <div>
            <h1>{{ detail.course.name }}</h1>
            <p class="course-head__meta">
              {{ detail.course.teacher || '教师未填写' }} · {{ detail.course.year }} 年 · 已发布资料 {{ detail.course.materialCount }} 份
            </p>
            <p v-if="detail.course.description" class="course-head__desc">{{ detail.course.description }}</p>
          </div>
          <el-button type="primary" @click="openUpload">上传资料</el-button>
        </header>

        <div class="toolbar">
          <strong>资料列表（{{ detail.materials.length }}）</strong>
          <el-radio-group v-model="sort" size="small">
            <el-radio-button value="latest">最新更新</el-radio-button>
            <el-radio-button value="rating">按评分</el-radio-button>
          </el-radio-group>
        </div>

        <div v-loading="loading" class="material-list">
          <article v-for="item in detail.materials" :key="item.id" class="material-card" @click="goMaterial(item.id)">
            <div>
              <h3>{{ item.title }}</h3>
              <p class="meta">
                上传者 {{ item.uploaderNickname }} · 更新于 {{ item.updatedAt.slice(0, 10) }}
                <template v-if="item.attachmentCount"> · 附件 {{ item.attachmentCount }}</template>
              </p>
            </div>
            <div class="stats">
              <el-rate :model-value="Number(item.ratingAvg)" disabled size="small" />
              <span>{{ Number(item.ratingAvg).toFixed(1) }}（{{ item.ratingCount }} 人）· 评论 {{ item.commentCount }}</span>
            </div>
          </article>
          <p v-if="detail.materials.length === 0" class="empty-tip">该课程还没有已发布的资料，来上传第一份吧。</p>
        </div>
      </template>
      <el-skeleton v-else :rows="6" animated />
    </div>

    <UploadMaterialDialog
      v-if="detail"
      v-model="uploadVisible"
      category="COURSE"
      :course-id="detail.course.id"
      :course-name="detail.course.name"
      @uploaded="load"
    />
  </div>
</template>

<style scoped>
.detail-page {
  padding: 24px 0 56px;
}

.back {
  margin-bottom: 10px;
}

.course-head {
  display: flex;
  flex-wrap: wrap;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding: 18px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
  margin-bottom: 16px;
}

.course-head h1 {
  margin: 0 0 6px;
  font-size: 22px;
}

.course-head__meta {
  margin: 0 0 6px;
  color: var(--campus-text-secondary);
  font-size: 13px;
}

.course-head__desc {
  margin: 0;
  font-size: 14px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.material-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 80px;
}

.material-card {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 14px 16px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  background: var(--campus-surface);
  cursor: pointer;
}

.material-card:hover {
  border-color: var(--campus-primary);
}

.material-card h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.meta {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 12px;
}

.stats {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  font-size: 12px;
  color: var(--campus-text-secondary);
}

.empty-tip {
  color: var(--campus-text-secondary);
  font-size: 13px;
}
</style>
