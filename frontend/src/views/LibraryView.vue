<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as lib from '@/api/library'
import type { MaterialSummary } from '@/api/library'
import UploadMaterialDialog from '@/components/UploadMaterialDialog.vue'
import { useUserStore } from '@/stores/user'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const tab = ref<'courses' | 'resources' | 'mine'>((route.query.tab as 'courses' | 'resources' | 'mine') || 'courses')

// ---------- 课程 ----------
const courseQuery = reactive({ keyword: '', teacher: '', year: undefined as number | undefined })
const courses = ref<lib.CourseView[]>([])
const courseLoading = ref(false)

async function loadCourses() {
  courseLoading.value = true
  try {
    courses.value = await lib.fetchCourses({
      keyword: courseQuery.keyword.trim() || undefined,
      teacher: courseQuery.teacher.trim() || undefined,
      year: courseQuery.year || undefined,
    })
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载课程失败')
  } finally {
    courseLoading.value = false
  }
}

// ---------- 资源分享 ----------
const resourceQuery = reactive({ keyword: '', sort: 'latest' as 'latest' | 'rating', page: 1, size: 10 })
const resources = ref<MaterialSummary[]>([])
const resourceTotal = ref(0)
const resourceLoading = ref(false)

async function loadResources() {
  resourceLoading.value = true
  try {
    const page = await lib.fetchMaterials({ category: 'RESOURCE', ...resourceQuery })
    resources.value = page.records
    resourceTotal.value = page.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载资源失败')
  } finally {
    resourceLoading.value = false
  }
}

// ---------- 我的上传 ----------
const mine = ref<MaterialSummary[]>([])
const mineLoading = ref(false)

async function loadMine() {
  if (!userStore.isLoggedIn) {
    mine.value = []
    return
  }
  mineLoading.value = true
  try {
    mine.value = await lib.fetchMyMaterials()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载我的上传失败')
  } finally {
    mineLoading.value = false
  }
}

const uploadVisible = ref(false)

function openUpload() {
  if (!userStore.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: '/library?tab=resources' } })
    return
  }
  uploadVisible.value = true
}

async function removeMine(row: MaterialSummary) {
  try {
    await ElMessageBox.confirm(`确定删除「${row.title}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await lib.deleteMyMaterial(row.id)
    ElMessage.success('已删除')
    await loadMine()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

const STATUS_LABEL: Record<string, string> = { PENDING: '待审核', APPROVED: '已发布', REJECTED: '已驳回', HIDDEN: '已下架' }
const STATUS_TYPE: Record<string, 'warning' | 'success' | 'danger' | 'info'> = {
  PENDING: 'warning',
  APPROVED: 'success',
  REJECTED: 'danger',
  HIDDEN: 'info',
}

function goMaterial(id: number) {
  router.push({ name: 'material-detail', params: { id } })
}

function goCourse(id: number) {
  router.push({ name: 'course-detail', params: { id } })
}

function searchResources() {
  resourceQuery.page = 1
  void loadResources()
}

function onTabChange(name: string | number) {
  if (name === 'mine') void loadMine()
}

onMounted(() => {
  void loadCourses()
  void loadResources()
  void loadMine()
})

watch(tab, (value) => {
  router.replace({ query: { ...route.query, tab: value } })
})
</script>

<template>
  <div class="library-page">
    <div class="container">
      <header class="page-head">
        <h1>课程资料库</h1>
        <p>沉淀计算机相关课程的学习资料与笔记，支持 Markdown 与附件；资源分享可全文检索标题与正文。</p>
        <div class="sub-links">
          <router-link :to="{ name: 'platforms' }" class="sub-link">学习平台 ›</router-link>
          <router-link :to="{ name: 'notices' }" class="sub-link">通知公告 ›</router-link>
        </div>
      </header>

      <el-tabs v-model="tab" @tab-change="onTabChange">
        <!-- 课程 -->
        <el-tab-pane label="课程" name="courses">
          <div class="search-row">
            <el-input v-model="courseQuery.keyword" placeholder="课程名称" clearable style="max-width: 200px" @keyup.enter="loadCourses" />
            <el-input v-model="courseQuery.teacher" placeholder="授课教师" clearable style="max-width: 160px" @keyup.enter="loadCourses" />
            <el-input-number v-model="courseQuery.year" :min="2000" :max="2100" :controls="false" placeholder="开课年份" style="width: 120px" />
            <el-button type="primary" @click="loadCourses">搜索</el-button>
          </div>
          <div v-loading="courseLoading" class="course-grid">
            <article v-for="course in courses" :key="course.id" class="course-card" @click="goCourse(course.id)">
              <div class="course-card__head">
                <h3>{{ course.name }}</h3>
                <el-tag size="small" effect="plain">{{ course.year }} 年</el-tag>
              </div>
              <p class="course-card__teacher">{{ course.teacher || '教师未填写' }}</p>
              <p class="course-card__desc">{{ course.description || '暂无简介' }}</p>
              <span class="course-card__count">已发布资料 {{ course.materialCount }} 份</span>
            </article>
            <p v-if="!courseLoading && courses.length === 0" class="empty-tip">没有找到匹配的课程</p>
          </div>
        </el-tab-pane>

        <!-- 资源分享 -->
        <el-tab-pane label="资源分享" name="resources">
          <div class="search-row">
            <el-input
              v-model="resourceQuery.keyword"
              placeholder="搜索资源标题与正文内容"
              clearable
              style="max-width: 320px"
              @keyup.enter="searchResources"
            />
            <el-select v-model="resourceQuery.sort" style="width: 130px" @change="searchResources">
              <el-option label="最新更新" value="latest" />
              <el-option label="按评分" value="rating" />
            </el-select>
            <el-button type="primary" @click="searchResources">搜索</el-button>
            <el-button type="success" plain @click="openUpload">上传学习资源</el-button>
          </div>
          <div v-loading="resourceLoading" class="material-list">
            <article v-for="item in resources" :key="item.id" class="material-card" @click="goMaterial(item.id)">
              <div class="material-card__main">
                <h3>{{ item.title }}</h3>
                <p class="material-card__meta">
                  上传者 {{ item.uploaderNickname }} · 更新于 {{ item.updatedAt.slice(0, 10) }} · 浏览 {{ item.viewCount }}
                  <template v-if="item.attachmentCount"> · 附件 {{ item.attachmentCount }}</template>
                </p>
              </div>
              <div class="material-card__stats">
                <el-rate :model-value="Number(item.ratingAvg)" disabled size="small" />
                <span>{{ Number(item.ratingAvg).toFixed(1) }}（{{ item.ratingCount }} 人）· 评论 {{ item.commentCount }}</span>
              </div>
            </article>
            <p v-if="!resourceLoading && resources.length === 0" class="empty-tip">暂无资源，换个关键词试试或上传第一份资源</p>
          </div>
          <el-pagination
            v-if="resourceTotal > resourceQuery.size"
            v-model:current-page="resourceQuery.page"
            :page-size="resourceQuery.size"
            :total="resourceTotal"
            layout="prev, pager, next"
            class="pager"
            @current-change="loadResources"
          />
        </el-tab-pane>

        <!-- 我的上传 -->
        <el-tab-pane label="我的上传" name="mine">
          <p v-if="!userStore.isLoggedIn" class="empty-tip">
            登录后查看你的上传记录，
            <el-button link type="primary" @click="router.push({ name: 'login', query: { redirect: '/library?tab=mine' } })">请先登录</el-button>
          </p>
          <el-table v-else v-loading="mineLoading" :data="mine" empty-text="还没有上传过资料">
            <el-table-column prop="title" label="标题" min-width="180" show-overflow-tooltip />
            <el-table-column label="分类" width="100">
              <template #default="{ row }">{{ row.category === 'COURSE' ? '课程资料' : '资源分享' }}</template>
            </el-table-column>
            <el-table-column prop="courseName" label="所属课程" width="120">
              <template #default="{ row }">{{ row.courseName || '—' }}</template>
            </el-table-column>
            <el-table-column label="状态" width="96">
              <template #default="{ row }">
                <el-tag :type="STATUS_TYPE[row.status] ?? 'info'" effect="plain">{{ STATUS_LABEL[row.status] ?? row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="reviewRemark" label="审核意见" min-width="120" show-overflow-tooltip />
            <el-table-column label="操作" width="130" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.status === 'APPROVED' || row.status === 'HIDDEN'" link type="primary" @click="goMaterial(row.id)">查看</el-button>
                <el-button link type="danger" @click="removeMine(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <UploadMaterialDialog v-model="uploadVisible" category="RESOURCE" @uploaded="loadResources" />
  </div>
</template>

<style scoped>
.library-page {
  padding: 24px 0 56px;
}

.page-head h1 {
  margin: 0 0 4px;
  font-size: 22px;
}

.page-head p {
  margin: 0 0 14px;
  color: var(--campus-text-secondary);
  font-size: 13px;
}

.search-row {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  margin-bottom: 14px;
}

.course-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 14px;
  min-height: 60px;
}

.course-card {
  padding: 16px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
  cursor: pointer;
  transition:
    box-shadow 0.15s ease,
    transform 0.15s ease;
}

.course-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 8px 20px rgba(31, 36, 48, 0.08);
}

.course-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.course-card h3 {
  margin: 0;
  font-size: 16px;
}

.course-card__teacher {
  margin: 4px 0 8px;
  color: var(--campus-text-secondary);
  font-size: 13px;
}

.course-card__desc {
  margin: 0 0 10px;
  color: var(--campus-text-secondary);
  font-size: 13px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 38px;
}

.course-card__count {
  font-size: 12px;
  color: var(--campus-primary);
}

.material-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  min-height: 60px;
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

.material-card__main {
  min-width: 0;
  flex: 1;
}

.material-card h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.material-card__meta {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 12px;
}

.material-card__stats {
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
  padding: 12px 0;
}

.pager {
  margin-top: 14px;
  justify-content: center;
}

@media (max-width: 900px) {
  .course-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 600px) {
  .course-grid {
    grid-template-columns: 1fr;
  }
}

.sub-links {
  display: flex;
  gap: 14px;
  margin-top: 6px;
  font-size: 13px;
}

.sub-link {
  color: var(--campus-primary);
}
</style>
