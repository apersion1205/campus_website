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

const tab = ref<'courses' | 'resources' | 'paid' | 'mine'>(
  (['courses', 'resources', 'paid', 'mine'].includes(String(route.query.tab)) ? (route.query.tab as 'courses' | 'resources' | 'paid' | 'mine') : 'courses'),
)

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
const editDialog = reactive({ visible: false, saving: false, id: 0, title: '', contentMd: '' })

async function openEdit(row: MaterialSummary) {
  editDialog.id = row.id
  editDialog.title = row.title
  editDialog.contentMd = ''
  editDialog.visible = true
  try {
    const d = await lib.fetchMaterialDetail(row.id)
    editDialog.contentMd = d.contentMd ?? ''
  } catch {
    // 正文加载失败时保留空正文，可仅修改标题
  }
}

async function submitEdit() {
  if (!editDialog.title.trim()) {
    ElMessage.warning('请填写资料标题')
    return
  }
  editDialog.saving = true
  try {
    await lib.updateMyMaterial(editDialog.id, { title: editDialog.title.trim(), contentMd: editDialog.contentMd })
    ElMessage.success('已修改并重新提交审核')
    editDialog.visible = false
    await loadMine()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交失败')
  } finally {
    editDialog.saving = false
  }
}

// ---------- 正版/付费资源 ----------
const paidResources = ref<lib.PaidResourceView[]>([])
const paidLoading = ref(false)
const credentialStatuses = reactive<Record<number, lib.CredentialStatus>>({})
const bindDialog = reactive({
  visible: false,
  saving: false,
  resource: null as lib.PaidResourceView | null,
  credential: '',
})

async function loadPaid() {
  paidLoading.value = true
  try {
    paidResources.value = await lib.fetchPaidResources()
    if (userStore.isLoggedIn) {
      await Promise.all(
        paidResources.value
          .filter((r) => r.credentialType === 'PERSONAL_TOKEN')
          .map(async (r) => {
            try {
              credentialStatuses[r.id] = await lib.fetchCredentialStatus(r.id)
            } catch {
              // 忽略单条状态加载失败
            }
          }),
      )
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载正版资源失败')
  } finally {
    paidLoading.value = false
  }
}

function openOfficial(url: string) {
  window.open(url, '_blank', 'noopener,noreferrer')
}

async function downloadPaid(item: lib.PaidResourceView) {
  if (item.credentialType === 'LINK_ONLY') {
    openOfficial(item.officialUrl)
    return
  }
  if (!userStore.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: '/library?tab=paid' } })
    return
  }
  try {
    const access = await lib.requestPaidAccess(item.id)
    ElMessage.success(access.message || '校验通过，即将前往官方页面')
    openOfficial(access.downloadUrl || item.officialUrl)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '获取下载入口失败')
  }
}

function openBind(item: lib.PaidResourceView) {
  if (!userStore.isLoggedIn) {
    router.push({ name: 'login', query: { redirect: '/library?tab=paid' } })
    return
  }
  bindDialog.resource = item
  bindDialog.credential = ''
  bindDialog.visible = true
}

async function submitBind() {
  if (!bindDialog.resource) return
  if (!bindDialog.credential.trim()) {
    ElMessage.warning('请输入本人账号的个人令牌或授权码')
    return
  }
  bindDialog.saving = true
  try {
    credentialStatuses[bindDialog.resource.id] = await lib.bindCredential(
      bindDialog.resource.id,
      bindDialog.credential.trim(),
    )
    bindDialog.credential = ''
    bindDialog.visible = false
    ElMessage.success('凭证已通过官方接口校验并加密保存')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '凭证校验失败')
  } finally {
    bindDialog.saving = false
  }
}

async function unbindPaid(item: lib.PaidResourceView) {
  try {
    await ElMessageBox.confirm(`确定解绑「${item.name}」的个人凭证吗？`, '解绑确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await lib.unbindCredential(item.id)
    credentialStatuses[item.id] = { resourceId: item.id, linkOnly: false, bound: false, verified: false }
    ElMessage.success('已解绑')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '解绑失败')
  }
}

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
  if (name === 'paid') void loadPaid()
}

onMounted(() => {
  void loadCourses()
  void loadResources()
  void loadMine()
  if (tab.value === 'paid') void loadPaid()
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
              <p class="course-card__teacher">{{ course.teacher || '教师未填写' }} · 已发布资料 {{ course.materialCount }} 份</p>
              <div v-if="course.textbookImages && course.textbookImages.length" class="course-card__textbook">
                <img
                  :src="lib.fileViewUrl(course.textbookImages[0].fileId)"
                  :alt="course.textbookImages[0].name || `${course.name} 教材照`"
                  loading="lazy"
                />
                <span v-if="course.textbookImages[0].name" class="course-card__textbook-name">
                  {{ course.textbookImages[0].name }}
                </span>
              </div>
              <p class="course-card__desc">{{ course.description || '暂无简介' }}</p>
              <span class="course-card__count">查看课程资料 ›</span>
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
                  <el-tag v-if="item.origin === 'CRAWLER'" size="small" type="success" effect="plain">开源同步</el-tag>
                  <el-tag v-if="item.license" size="small" effect="plain">{{ item.license }}</el-tag>
                  上传者 {{ item.uploaderNickname }} · 更新于 {{ item.updatedAt.slice(0, 10) }} · 浏览 {{ item.viewCount }}
                  <template v-if="item.likeCount"> · 点赞 {{ item.likeCount }}</template>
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

        <!-- 正版/付费资源 -->
        <el-tab-pane label="正版软件/付费资源" name="paid">
          <p class="paid-tip">
            平台仅提供官方入口，不保存第三方账号密码、不代理下载付费软件。需使用本人已购账号的资源，请前往官网登录后下载；
            若平台提供官方个人令牌校验接口，可绑定令牌后快速跳转官方下载页。
          </p>
          <div v-loading="paidLoading" class="paid-grid">
            <article v-for="item in paidResources" :key="item.id" class="paid-card">
              <div class="paid-card__head">
                <h3>{{ item.name }}</h3>
                <el-tag v-if="item.requiresAccount" size="small" type="warning" effect="plain">需本人账号</el-tag>
                <el-tag v-else size="small" type="success" effect="plain">公开可用</el-tag>
              </div>
              <p class="paid-card__vendor">{{ item.vendor || '官方资源' }}</p>
              <p class="paid-card__desc">{{ item.description || '请前往官方页面查看详情与授权说明。' }}</p>
              <div class="paid-card__actions">
                <el-button type="primary" size="small" @click="downloadPaid(item)">
                  {{ item.credentialType === 'PERSONAL_TOKEN' && credentialStatuses[item.id]?.verified ? '前往官方下载' : '前往官方页面' }}
                </el-button>
                <template v-if="item.credentialType === 'PERSONAL_TOKEN'">
                  <el-tag v-if="credentialStatuses[item.id]?.verified" size="small" type="success">
                    已校验 {{ credentialStatuses[item.id]?.hint }}
                  </el-tag>
                  <el-button v-else size="small" @click="openBind(item)">绑定个人令牌</el-button>
                  <el-button link type="danger" size="small" @click="unbindPaid(item)">解绑</el-button>
                </template>
              </div>
            </article>
            <p v-if="!paidLoading && paidResources.length === 0" class="empty-tip">暂无正版资源</p>
          </div>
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
            <el-table-column label="操作" width="190" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" @click="goMaterial(row.id)">查看</el-button>
                <el-button v-if="row.status === 'REJECTED'" link type="warning" @click="openEdit(row)">修改重提</el-button>
                <el-button link type="danger" @click="removeMine(row)">删除</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <UploadMaterialDialog v-model="uploadVisible" category="RESOURCE" @uploaded="loadResources" />

    <el-dialog v-model="editDialog.visible" title="修改并重新提交审核" width="min(560px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="资料标题" required>
          <el-input v-model="editDialog.title" maxlength="128" />
        </el-form-item>
        <el-form-item label="Markdown 正文">
          <el-input
            v-model="editDialog.contentMd"
            type="textarea"
            :rows="8"
            maxlength="50000"
            placeholder="可修改正文内容"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="editDialog.saving" @click="submitEdit">提交审核</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="bindDialog.visible" title="绑定本人已购账号的个人令牌" width="min(520px, 92vw)">
      <p class="paid-tip">
        「{{ bindDialog.resource?.name }}」需要校验你本人的已购账号。请填写该平台官方提供的个人访问令牌/授权码，
        <strong>不要填写账号密码</strong>；后端会先调用官方接口校验，通过后使用 AES-GCM 加密保存，仅用于获取官方下载入口。
      </p>
      <el-input
        v-model="bindDialog.credential"
        type="password"
        show-password
        maxlength="4096"
        placeholder="粘贴官方个人令牌 / 授权码"
      />
      <template #footer>
        <el-button @click="bindDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="bindDialog.saving" @click="submitBind">校验并绑定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.library-page {
  padding: 24px 0 56px;
}

.page-head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.page-head p {
  margin: 0 0 14px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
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
  font-size: 19.2px;
}

.course-card__teacher {
  margin: 4px 0 8px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.course-card__textbook {
  margin: 0 0 10px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.course-card__textbook img {
  width: 100%;
  height: 132px;
  object-fit: cover;
  border-radius: 8px;
  border: 1px solid var(--campus-border);
  background: var(--campus-bg);
}

.course-card__textbook-name {
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.course-card__desc {
  margin: 0 0 10px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  min-height: 38px;
}

.course-card__count {
  font-size: 14.4px;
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
  font-size: 18px;
}

.material-card__meta {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.material-card__stats {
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

.paid-tip {
  margin: 0 0 12px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  line-height: 1.6;
}

.paid-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 14px;
  min-height: 60px;
}

.paid-card {
  padding: 16px;
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.paid-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.paid-card__head h3 {
  margin: 0;
  font-size: 19.2px;
}

.paid-card__vendor {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.paid-card__desc {
  margin: 0 0 6px;
  font-size: 15.6px;
  line-height: 1.6;
}

.paid-card__actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-top: auto;
}

@media (max-width: 720px) {
  .paid-grid {
    grid-template-columns: 1fr;
  }
}
</style>
