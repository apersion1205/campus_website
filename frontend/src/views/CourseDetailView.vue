<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminLib from '@/api/adminLibrary'
import * as lib from '@/api/library'
import type { CourseDetail } from '@/api/library'
import UploadMaterialDialog from '@/components/UploadMaterialDialog.vue'
import { useUserStore } from '@/stores/user'
import { compressImage } from '@/utils/image'
import { goBack } from '@/utils/navigation'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const detail = ref<CourseDetail | null>(null)
const loading = ref(false)
const sort = ref<'latest' | 'rating'>('latest')
const uploadVisible = ref(false)

const canManageCourse = computed(() => userStore.hasPermission('course:manage'))
const textbookImages = computed(() => detail.value?.course.textbookImages ?? [])
const textbookPreviewUrls = computed(() => textbookImages.value.map((img) => lib.fileViewUrl(img.fileId)))
const textbookName = ref('')
const textbookUploading = ref(false)
const textbookInput = ref<HTMLInputElement | null>(null)

function backToPrevious() {
  goBack(router, { name: 'library' })
}

function pickTextbookImage() {
  textbookInput.value?.click()
}

async function onTextbookImageChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file || !detail.value) return
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    return
  }
  textbookUploading.value = true
  try {
    const compressed = await compressImage(file, { maxSide: 1280, quality: 0.85 })
    const updated = await adminLib.uploadCourseTextbookImage(detail.value.course.id, compressed, textbookName.value)
    detail.value.course = updated
    textbookName.value = ''
    ElMessage.success('教材照已上传')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '教材照上传失败')
  } finally {
    textbookUploading.value = false
  }
}

async function removeTextbookImage(fileId: number) {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm('确定删除这张教材照吗？', '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    detail.value.course = await adminLib.deleteCourseTextbookImage(detail.value.course.id, fileId)
    ElMessage.success('已删除')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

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
      <el-button link type="primary" class="back" @click="backToPrevious">‹ 返回上一级</el-button>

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

        <section v-if="textbookImages.length > 0 || canManageCourse" class="textbook">
          <div class="textbook__head">
            <div>
              <strong>教材照</strong>
              <span class="textbook__hint">同一门课可能使用不同教材，上传当前教材封面便于同学辨认</span>
            </div>
            <div v-if="canManageCourse" class="textbook__actions">
              <el-input v-model="textbookName" placeholder="教材名称（可选）" maxlength="64" size="small" style="width: 170px" />
              <el-button size="small" type="primary" :loading="textbookUploading" @click="pickTextbookImage">
                上传教材照
              </el-button>
              <input
                ref="textbookInput"
                type="file"
                accept="image/png,image/jpeg,image/gif,image/webp"
                hidden
                @change="onTextbookImageChange"
              />
            </div>
          </div>
          <div v-if="textbookImages.length > 0" class="textbook__grid">
            <figure v-for="(img, idx) in textbookImages" :key="img.fileId" class="textbook__item">
              <el-image
                :src="lib.fileViewUrl(img.fileId)"
                :preview-src-list="textbookPreviewUrls"
                :initial-index="idx"
                fit="cover"
                class="textbook__img"
              />
              <figcaption>
                <span class="textbook__name">{{ img.name || `教材 ${idx + 1}` }}</span>
                <el-button
                  v-if="canManageCourse"
                  link
                  type="danger"
                  size="small"
                  @click="removeTextbookImage(img.fileId)"
                >
                  删除
                </el-button>
              </figcaption>
            </figure>
          </div>
          <p v-else class="textbook__empty">暂无教材照{{ canManageCourse ? '，点击右上角上传' : '' }}</p>
        </section>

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
  font-size: 26.4px;
}

.course-head__meta {
  margin: 0 0 6px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.course-head__desc {
  margin: 0;
  font-size: 16.8px;
}

.textbook {
  padding: 14px 18px;
  margin-bottom: 16px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
}

.textbook__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.textbook__hint {
  margin-left: 10px;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.textbook__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.textbook__grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(150px, 1fr));
  gap: 12px;
}

.textbook__item {
  margin: 0;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  overflow: hidden;
  background: var(--campus-bg);
}

.textbook__img {
  display: block;
  width: 100%;
  height: 190px;
  cursor: zoom-in;
}

.textbook__item figcaption {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 6px 8px;
  font-size: 14.4px;
}

.textbook__name {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.textbook__empty {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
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
  font-size: 18px;
}

.meta {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.stats {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.empty-tip {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}
</style>
