<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminLib from '@/api/adminLibrary'
import type { ResourceSourceView } from '@/api/adminLibrary'
import type { CommentView, CourseView, FeedbackView, MaterialSummary, PaidResourceView, SensitiveWord } from '@/api/library'

const router = useRouter()
const tab = ref('materials')

const MATERIAL_STATUS: Record<string, string> = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', HIDDEN: '已下架' }
const FEEDBACK_STATUS: Record<string, string> = { PENDING: '待处理', PROCESSING: '处理中', RESOLVED: '已解决', REJECTED: '已驳回', CLOSED: '已关闭' }
const FEEDBACK_TYPE: Record<string, string> = { BUG: '缺陷', SUGGESTION: '建议', REPORT: '举报', OTHER: '其他' }
const COMMENT_STATUS: Record<string, string> = { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', HIDDEN: '已隐藏' }

// ---------- 资料审核 ----------
const materialStatus = ref('PENDING')
const materials = ref<MaterialSummary[]>([])
const materialTotal = ref(0)
const materialPage = ref(1)

async function loadMaterials() {
  try {
    const page = await adminLib.fetchAdminMaterials({ status: materialStatus.value || undefined, page: materialPage.value, size: 10 })
    materials.value = page.records
    materialTotal.value = page.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

async function materialAction(row: MaterialSummary, action: 'approve' | 'reject' | 'hide' | 'restore') {
  try {
    if (action === 'reject') {
      let remark = ''
      try {
        const r = await ElMessageBox.prompt('驳回原因（可选）', `驳回「${row.title}」`, { confirmButtonText: '驳回', cancelButtonText: '取消', inputPlaceholder: '可留空' })
        remark = r.value ?? ''
      } catch {
        return
      }
      await adminLib.rejectMaterial(row.id, remark.trim() || undefined)
    } else if (action === 'approve') {
      await adminLib.approveMaterial(row.id)
    } else if (action === 'hide') {
      await adminLib.hideMaterial(row.id)
    } else {
      await adminLib.restoreMaterial(row.id)
    }
    ElMessage.success('操作成功')
    await loadMaterials()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

// ---------- 评论审核 ----------
const commentStatus = ref('PENDING')
const comments = ref<CommentView[]>([])

async function loadComments() {
  try {
    comments.value = await adminLib.fetchAdminComments(commentStatus.value || undefined)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

async function commentAction(row: CommentView, action: 'approve' | 'reject' | 'hide') {
  try {
    if (action === 'approve') await adminLib.approveComment(row.id)
    else if (action === 'reject') await adminLib.rejectComment(row.id)
    else await adminLib.hideComment(row.id)
    ElMessage.success('操作成功')
    await loadComments()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

// ---------- 反馈 ----------
const feedbackStatus = ref('')
const feedback = ref<FeedbackView[]>([])
const handleDialog = reactive({ visible: false, saving: false, id: 0, title: '', status: 'RESOLVED', reply: '' })

async function loadFeedback() {
  try {
    feedback.value = await adminLib.fetchAdminFeedback({ status: feedbackStatus.value || undefined })
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

function openHandle(row: FeedbackView) {
  handleDialog.id = row.id
  handleDialog.title = row.title
  handleDialog.status = row.status === 'PENDING' ? 'RESOLVED' : row.status
  handleDialog.reply = row.adminReply ?? ''
  handleDialog.visible = true
}

async function submitHandle() {
  handleDialog.saving = true
  try {
    await adminLib.handleFeedback(handleDialog.id, handleDialog.status, handleDialog.reply.trim() || undefined)
    ElMessage.success('已处理')
    handleDialog.visible = false
    await loadFeedback()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  } finally {
    handleDialog.saving = false
  }
}

// ---------- 课程管理 ----------
const courses = ref<CourseView[]>([])
const courseDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: { name: '', teacher: '', year: new Date().getFullYear(), description: '', status: 'ACTIVE' as 'ACTIVE' | 'HIDDEN' },
})

async function loadCourses() {
  try {
    courses.value = await adminLib.fetchAdminCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

function openCourse(row?: CourseView) {
  courseDialog.editingId = row?.id ?? null
  Object.assign(courseDialog.form, {
    name: row?.name ?? '',
    teacher: row?.teacher ?? '',
    year: row?.year ?? new Date().getFullYear(),
    description: row?.description ?? '',
    status: (row?.status as 'ACTIVE' | 'HIDDEN') ?? 'ACTIVE',
  })
  courseDialog.visible = true
}

async function submitCourse() {
  if (!courseDialog.form.name.trim()) {
    ElMessage.warning('请填写课程名称')
    return
  }
  courseDialog.saving = true
  try {
    const payload: adminLib.CoursePayload = {
      name: courseDialog.form.name.trim(),
      teacher: courseDialog.form.teacher.trim() || undefined,
      year: courseDialog.form.year,
      description: courseDialog.form.description.trim() || undefined,
      status: courseDialog.form.status,
    }
    if (courseDialog.editingId) await adminLib.updateCourse(courseDialog.editingId, payload)
    else await adminLib.createCourse(payload)
    ElMessage.success('已保存')
    courseDialog.visible = false
    await loadCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    courseDialog.saving = false
  }
}

async function removeCourse(row: CourseView) {
  try {
    await ElMessageBox.confirm(`确定删除课程「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminLib.deleteCourse(row.id)
    ElMessage.success('已删除')
    await loadCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

// ---------- 敏感词 ----------
const words = ref<SensitiveWord[]>([])
const newWord = ref('')

async function loadWords() {
  try {
    words.value = await adminLib.fetchSensitiveWords()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  }
}

async function addWord() {
  if (!newWord.value.trim()) {
    ElMessage.warning('请输入敏感词')
    return
  }
  try {
    await adminLib.addSensitiveWord(newWord.value.trim())
    newWord.value = ''
    ElMessage.success('已添加，词库立即生效')
    await loadWords()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '添加失败')
  }
}

async function removeWord(row: SensitiveWord) {
  try {
    await adminLib.deleteSensitiveWord(row.id)
    ElMessage.success('已删除')
    await loadWords()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

// ---------- 开源资料抓取来源 ----------
const sources = ref<ResourceSourceView[]>([])
const sourceLoading = ref(false)
const crawlingAll = ref(false)
const sourceDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    name: '',
    sourceType: 'GITHUB_REPO' as 'GITHUB_REPO' | 'GITHUB_SEARCH' | 'URL',
    target: '',
    license: '',
    enabled: true,
    autoApprove: true,
    maxItems: 6,
  },
})

async function loadSources() {
  sourceLoading.value = true
  try {
    sources.value = await adminLib.fetchResourceSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载抓取来源失败')
  } finally {
    sourceLoading.value = false
  }
}

function openSource(row?: ResourceSourceView) {
  sourceDialog.editingId = row?.id ?? null
  Object.assign(sourceDialog.form, {
    name: row?.name ?? '',
    sourceType: (row?.sourceType as 'GITHUB_REPO' | 'GITHUB_SEARCH' | 'URL') ?? 'GITHUB_REPO',
    target: row?.target ?? '',
    license: row?.license ?? '',
    enabled: row ? row.enabled === 1 : true,
    autoApprove: row ? row.autoApprove === 1 : true,
    maxItems: row?.maxItems ?? 6,
  })
  sourceDialog.visible = true
}

async function submitSource() {
  if (!sourceDialog.form.name.trim() || !sourceDialog.form.target.trim()) {
    ElMessage.warning('请填写来源名称与目标')
    return
  }
  sourceDialog.saving = true
  try {
    const payload: adminLib.ResourceSourcePayload = {
      name: sourceDialog.form.name.trim(),
      sourceType: sourceDialog.form.sourceType,
      target: sourceDialog.form.target.trim(),
      license: sourceDialog.form.license.trim() || undefined,
      enabled: sourceDialog.form.enabled,
      autoApprove: sourceDialog.form.autoApprove,
      maxItems: sourceDialog.form.maxItems,
    }
    if (sourceDialog.editingId) await adminLib.updateResourceSource(sourceDialog.editingId, payload)
    else await adminLib.createResourceSource(payload)
    ElMessage.success('已保存')
    sourceDialog.visible = false
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    sourceDialog.saving = false
  }
}

async function removeSource(row: ResourceSourceView) {
  try {
    await ElMessageBox.confirm(`确定删除抓取来源「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminLib.deleteResourceSource(row.id)
    ElMessage.success('已删除')
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

function showCrawlResult(result: adminLib.CrawlResult) {
  const summary = `新增 ${result.created} 条，跳过 ${result.skipped} 条，失败 ${result.failed} 条`
  if (result.failed > 0) {
    ElMessage.warning(`同步完成：${summary}`)
  } else {
    ElMessage.success(`同步完成：${summary}`)
  }
}

async function crawlAll() {
  crawlingAll.value = true
  try {
    const result = await adminLib.crawlAllSources()
    showCrawlResult(result)
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '触发同步失败')
  } finally {
    crawlingAll.value = false
  }
}

async function crawlOne(row: ResourceSourceView) {
  try {
    const result = await adminLib.crawlSource(row.id)
    showCrawlResult(result)
    await loadSources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '触发同步失败')
  }
}

// ---------- 正版/付费资源管理 ----------
const paidResources = ref<PaidResourceView[]>([])
const paidDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    name: '',
    vendor: '',
    description: '',
    officialUrl: '',
    credentialType: 'LINK_ONLY' as 'LINK_ONLY' | 'PERSONAL_TOKEN',
    verifyUrl: '',
    requiresAccount: true,
    sortOrder: 0,
    status: 'APPROVED' as 'APPROVED' | 'HIDDEN',
  },
})

async function loadPaidResources() {
  try {
    paidResources.value = await adminLib.fetchAdminPaidResources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载正版资源失败')
  }
}

function openPaid(row?: PaidResourceView) {
  paidDialog.editingId = row?.id ?? null
  Object.assign(paidDialog.form, {
    name: row?.name ?? '',
    vendor: row?.vendor ?? '',
    description: row?.description ?? '',
    officialUrl: row?.officialUrl ?? '',
    credentialType: (row?.credentialType as 'LINK_ONLY' | 'PERSONAL_TOKEN') ?? 'LINK_ONLY',
    verifyUrl: row?.verifyUrl ?? '',
    requiresAccount: row?.requiresAccount ?? true,
    sortOrder: row?.sortOrder ?? 0,
    status: (row?.status as 'APPROVED' | 'HIDDEN') ?? 'APPROVED',
  })
  paidDialog.visible = true
}

async function submitPaid() {
  if (!paidDialog.form.name.trim() || !paidDialog.form.officialUrl.trim()) {
    ElMessage.warning('请填写名称与官方链接')
    return
  }
  if (paidDialog.form.credentialType === 'PERSONAL_TOKEN' && !paidDialog.form.verifyUrl.trim()) {
    ElMessage.warning('个人令牌类型必须填写官方校验接口')
    return
  }
  paidDialog.saving = true
  try {
    const payload: adminLib.PaidResourcePayload = {
      name: paidDialog.form.name.trim(),
      vendor: paidDialog.form.vendor.trim() || undefined,
      description: paidDialog.form.description.trim() || undefined,
      officialUrl: paidDialog.form.officialUrl.trim(),
      credentialType: paidDialog.form.credentialType,
      verifyUrl: paidDialog.form.credentialType === 'PERSONAL_TOKEN' ? paidDialog.form.verifyUrl.trim() : undefined,
      requiresAccount: paidDialog.form.requiresAccount,
      sortOrder: paidDialog.form.sortOrder,
      status: paidDialog.form.status,
    }
    if (paidDialog.editingId) await adminLib.updatePaidResource(paidDialog.editingId, payload)
    else await adminLib.createPaidResource(payload)
    ElMessage.success('已保存')
    paidDialog.visible = false
    await loadPaidResources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    paidDialog.saving = false
  }
}

async function removePaid(row: PaidResourceView) {
  try {
    await ElMessageBox.confirm(`确定删除正版资源「${row.name}」吗？`, '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await adminLib.deletePaidResource(row.id)
    ElMessage.success('已删除')
    await loadPaidResources()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}
function openMaterial(id: number) {
  router.push({ name: 'material-detail', params: { id } })
}

onMounted(() => {
  void loadMaterials()
  void loadComments()
  void loadFeedback()
  void loadCourses()
  void loadWords()
  void loadSources()
  void loadPaidResources()
})
</script>

<template>
  <div>
    <header class="page-head">
      <h1>资料库管理</h1>
      <p>资料审核、评论审核、反馈处理、课程管理、开源抓取来源、正版资源与敏感词维护。</p>
    </header>

    <el-tabs v-model="tab">
      <el-tab-pane label="资料审核" name="materials">
        <div class="filter-row">
          <el-select v-model="materialStatus" style="width: 130px" @change="materialPage = 1; loadMaterials()">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
            <el-option label="已下架" value="HIDDEN" />
            <el-option label="全部" value="" />
          </el-select>
          <el-button @click="loadMaterials">刷新</el-button>
        </div>
        <el-table :data="materials" empty-text="暂无资料">
          <el-table-column label="标题" min-width="180" show-overflow-tooltip>
            <template #default="{ row }">
              <el-button link type="primary" @click="openMaterial(row.id)">{{ row.title }}</el-button>
            </template>
          </el-table-column>
          <el-table-column label="分类" width="90">
            <template #default="{ row }">{{ row.category === 'COURSE' ? '课程资料' : '资源分享' }}</template>
          </el-table-column>
          <el-table-column prop="courseName" label="课程" width="100">
            <template #default="{ row }">{{ row.courseName || '—' }}</template>
          </el-table-column>
          <el-table-column prop="uploaderNickname" label="上传者" width="100" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag effect="plain" :type="row.status === 'APPROVED' ? 'success' : row.status === 'PENDING' ? 'warning' : row.status === 'REJECTED' ? 'danger' : 'info'">
                {{ MATERIAL_STATUS[row.status] ?? row.status }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="createdAt" label="提交时间" width="160" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING' || row.status === 'REJECTED'">
                <el-button link type="success" @click="materialAction(row, 'approve')">通过</el-button>
                <el-button v-if="row.status === 'PENDING'" link type="danger" @click="materialAction(row, 'reject')">驳回</el-button>
              </template>
              <el-button v-if="row.status === 'APPROVED'" link type="warning" @click="materialAction(row, 'hide')">下架</el-button>
              <el-button v-if="row.status === 'HIDDEN'" link type="success" @click="materialAction(row, 'restore')">恢复</el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination v-if="materialTotal > 10" v-model:current-page="materialPage" :page-size="10" :total="materialTotal" layout="prev, pager, next" class="pager" @current-change="loadMaterials" />
      </el-tab-pane>

      <el-tab-pane label="评论审核" name="comments">
        <div class="filter-row">
          <el-select v-model="commentStatus" style="width: 130px" @change="loadComments">
            <el-option label="待审核" value="PENDING" />
            <el-option label="已通过" value="APPROVED" />
            <el-option label="已驳回" value="REJECTED" />
            <el-option label="已隐藏" value="HIDDEN" />
            <el-option label="全部" value="" />
          </el-select>
          <el-button @click="loadComments">刷新</el-button>
        </div>
        <el-table :data="comments" empty-text="暂无评论">
          <el-table-column prop="nickname" label="用户" width="110" />
          <el-table-column label="回复关系" width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <template v-if="row.parentId">回复 @{{ row.replyToNickname || `评论#${row.parentId}` }}</template>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column prop="content" label="内容" min-width="220" show-overflow-tooltip />
          <el-table-column label="敏感词" width="90">
            <template #default="{ row }">
              <el-tag v-if="row.sensitiveHit === 1" type="danger" effect="plain">命中</el-tag>
              <span v-else>—</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ COMMENT_STATUS[row.status] ?? row.status }}</template>
          </el-table-column>
          <el-table-column prop="createdAt" label="时间" width="160" />
          <el-table-column label="操作" width="150" fixed="right">
            <template #default="{ row }">
              <template v-if="row.status === 'PENDING'">
                <el-button link type="success" @click="commentAction(row, 'approve')">通过</el-button>
                <el-button link type="danger" @click="commentAction(row, 'reject')">驳回</el-button>
              </template>
              <el-button v-if="row.status === 'APPROVED'" link type="warning" @click="commentAction(row, 'hide')">隐藏</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="反馈处理" name="feedback">
        <div class="filter-row">
          <el-select v-model="feedbackStatus" style="width: 130px" @change="loadFeedback">
            <el-option label="全部" value="" />
            <el-option v-for="(label, key) in FEEDBACK_STATUS" :key="key" :label="label" :value="key" />
          </el-select>
          <el-button @click="loadFeedback">刷新</el-button>
        </div>
        <el-table :data="feedback" empty-text="暂无反馈">
          <el-table-column label="类型" width="80">
            <template #default="{ row }">{{ FEEDBACK_TYPE[row.type] ?? row.type }}</template>
          </el-table-column>
          <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
          <el-table-column prop="content" label="内容" min-width="200" show-overflow-tooltip />
          <el-table-column prop="submitterNickname" label="提交人" width="100" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">{{ FEEDBACK_STATUS[row.status] ?? row.status }}</template>
          </el-table-column>
          <el-table-column prop="adminReply" label="回复" min-width="120" show-overflow-tooltip />
          <el-table-column label="操作" width="90" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openHandle(row)">处理</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="课程管理" name="courses">
        <div class="filter-row">
          <el-button type="primary" @click="openCourse()">新增课程</el-button>
          <span class="hint">教材照在「课程详情页」上传与管理（需课程管理权限）</span>
        </div>
        <el-table :data="courses" empty-text="暂无课程">
          <el-table-column prop="name" label="课程名称" min-width="140" />
          <el-table-column prop="teacher" label="教师" width="100" />
          <el-table-column prop="year" label="年份" width="80" />
          <el-table-column prop="materialCount" label="资料数" width="80" />
          <el-table-column label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" effect="plain">{{ row.status === 'ACTIVE' ? '正常' : '已隐藏' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openCourse(row)">编辑</el-button>
              <el-button link type="danger" @click="removeCourse(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="开源抓取" name="sources">
        <div class="filter-row">
          <el-button type="primary" :loading="crawlingAll" @click="crawlAll">立即同步全部来源</el-button>
          <el-button @click="openSource()">新增来源</el-button>
          <el-button @click="loadSources">刷新</el-button>
          <span class="hint">仅抓取 MIT / Apache-2.0 / CC-BY 等开放许可的中文技术/科普文章（Markdown）与中文可读 PDF；自动过滤英文内容与书单式链接列表；每 6 小时自动增量同步</span>
        </div>
        <el-table v-loading="sourceLoading" :data="sources" empty-text="暂无抓取来源">
          <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
          <el-table-column label="类型" width="130">
            <template #default="{ row }">
              {{ row.sourceType === 'GITHUB_REPO' ? 'GitHub 仓库' : row.sourceType === 'GITHUB_SEARCH' ? 'GitHub 搜索' : '白名单直链' }}
            </template>
          </el-table-column>
          <el-table-column prop="target" label="目标" min-width="200" show-overflow-tooltip />
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.enabled === 1 ? 'success' : 'info'" effect="plain">{{ row.enabled === 1 ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="maxItems" label="单次上限" width="90" />
          <el-table-column prop="lastSyncAt" label="最近同步" width="160" />
          <el-table-column prop="lastResult" label="最近结果" min-width="160" show-overflow-tooltip />
          <el-table-column label="操作" width="190" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="crawlOne(row)">同步</el-button>
              <el-button link type="primary" @click="openSource(row)">编辑</el-button>
              <el-button link type="danger" @click="removeSource(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="正版资源" name="paid">
        <div class="filter-row">
          <el-button type="primary" @click="openPaid()">新增正版资源</el-button>
          <el-button @click="loadPaidResources">刷新</el-button>
          <span class="hint">仅提供官方入口；PERSONAL_TOKEN 需配置官方校验接口（GET + Authorization: Bearer）</span>
        </div>
        <el-table :data="paidResources" empty-text="暂无正版资源">
          <el-table-column prop="name" label="名称" min-width="160" show-overflow-tooltip />
          <el-table-column prop="vendor" label="厂商" width="100" />
          <el-table-column label="类型" width="120">
            <template #default="{ row }">{{ row.credentialType === 'PERSONAL_TOKEN' ? '个人令牌' : '官方链接' }}</template>
          </el-table-column>
          <el-table-column label="状态" width="80">
            <template #default="{ row }">
              <el-tag :type="row.status === 'APPROVED' ? 'success' : 'info'" effect="plain">{{ row.status === 'APPROVED' ? '上架' : '隐藏' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="sortOrder" label="排序" width="70" />
          <el-table-column prop="officialUrl" label="官方链接" min-width="200" show-overflow-tooltip />
          <el-table-column label="操作" width="120" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" @click="openPaid(row)">编辑</el-button>
              <el-button link type="danger" @click="removePaid(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="敏感词" name="words">
        <div class="filter-row">
          <el-input v-model="newWord" placeholder="输入敏感词" maxlength="64" style="max-width: 240px" @keyup.enter="addWord" />
          <el-button type="primary" @click="addWord">添加</el-button>
          <span class="hint">命中敏感词的评论会自动标记并排在审核列表前面</span>
        </div>
        <div class="word-list">
          <el-tag v-for="word in words" :key="word.id" closable type="danger" effect="plain" @close="removeWord(word)">
            {{ word.word }}
          </el-tag>
          <span v-if="words.length === 0" class="hint">词库为空</span>
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 课程弹窗 -->
    <el-dialog v-model="courseDialog.visible" :title="courseDialog.editingId ? '编辑课程' : '新增课程'" width="min(520px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="课程名称" required><el-input v-model="courseDialog.form.name" maxlength="128" /></el-form-item>
        <div class="form-row">
          <el-form-item label="授课教师"><el-input v-model="courseDialog.form.teacher" maxlength="64" /></el-form-item>
          <el-form-item label="开课年份"><el-input-number v-model="courseDialog.form.year" :min="2000" :max="2100" style="width: 100%" /></el-form-item>
        </div>
        <el-form-item label="简介"><el-input v-model="courseDialog.form.description" type="textarea" :rows="3" maxlength="1000" /></el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="courseDialog.form.status">
            <el-radio-button value="ACTIVE">正常</el-radio-button>
            <el-radio-button value="HIDDEN">隐藏</el-radio-button>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="courseDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="courseDialog.saving" @click="submitCourse">保存</el-button>
      </template>
    </el-dialog>

    <!-- 抓取来源弹窗 -->
    <el-dialog v-model="sourceDialog.visible" :title="sourceDialog.editingId ? '编辑抓取来源' : '新增抓取来源'" width="min(560px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="来源名称" required><el-input v-model="sourceDialog.form.name" maxlength="64" /></el-form-item>
        <el-form-item label="来源类型" required>
          <el-select v-model="sourceDialog.form.sourceType" style="width: 100%">
            <el-option label="GitHub 仓库（owner/repo）" value="GITHUB_REPO" />
            <el-option label="GitHub 搜索（仅开放许可仓库）" value="GITHUB_SEARCH" />
            <el-option label="白名单直链（Markdown / PDF）" value="URL" />
          </el-select>
        </el-form-item>
        <el-form-item label="目标" required>
          <el-input
            v-model="sourceDialog.form.target"
            type="textarea"
            :rows="2"
            maxlength="512"
            :placeholder="sourceDialog.form.sourceType === 'GITHUB_REPO' ? '如 Snailclimb/JavaGuide' : sourceDialog.form.sourceType === 'GITHUB_SEARCH' ? '如 computer science notes in:name,description stars:>500 license:mit' : 'https://example.com/docs/readme.md'"
          />
        </el-form-item>
        <el-form-item label="许可证说明（白名单直链建议填写）"><el-input v-model="sourceDialog.form.license" maxlength="64" placeholder="如 MIT / CC-BY-4.0" /></el-form-item>
        <div class="form-row">
          <el-form-item label="单次同步上限"><el-input-number v-model="sourceDialog.form.maxItems" :min="1" :max="50" style="width: 100%" /></el-form-item>
          <el-form-item label="自动发布">
            <el-switch v-model="sourceDialog.form.autoApprove" />
          </el-form-item>
          <el-form-item label="启用">
            <el-switch v-model="sourceDialog.form.enabled" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="sourceDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="sourceDialog.saving" @click="submitSource">保存</el-button>
      </template>
    </el-dialog>

    <!-- 正版资源弹窗 -->
    <el-dialog v-model="paidDialog.visible" :title="paidDialog.editingId ? '编辑正版资源' : '新增正版资源'" width="min(560px, 92vw)">
      <el-form label-position="top">
        <div class="form-row">
          <el-form-item label="名称" required><el-input v-model="paidDialog.form.name" maxlength="128" /></el-form-item>
          <el-form-item label="厂商/平台"><el-input v-model="paidDialog.form.vendor" maxlength="128" /></el-form-item>
        </div>
        <el-form-item label="简介与授权说明"><el-input v-model="paidDialog.form.description" type="textarea" :rows="3" maxlength="1000" /></el-form-item>
        <el-form-item label="官方页面（购买/下载/登录入口）" required><el-input v-model="paidDialog.form.officialUrl" maxlength="512" /></el-form-item>
        <el-form-item label="凭证类型">
          <el-radio-group v-model="paidDialog.form.credentialType">
            <el-radio-button value="LINK_ONLY">官方链接</el-radio-button>
            <el-radio-button value="PERSONAL_TOKEN">个人令牌（官方 API 校验）</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="paidDialog.form.credentialType === 'PERSONAL_TOKEN'" label="官方凭证校验接口（GET，Authorization: Bearer <令牌>，2xx 视为有效）" required>
          <el-input v-model="paidDialog.form.verifyUrl" maxlength="512" />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="需本人已购账号"><el-switch v-model="paidDialog.form.requiresAccount" /></el-form-item>
          <el-form-item label="排序"><el-input-number v-model="paidDialog.form.sortOrder" :min="0" /></el-form-item>
          <el-form-item label="状态">
            <el-radio-group v-model="paidDialog.form.status">
              <el-radio-button value="APPROVED">上架</el-radio-button>
              <el-radio-button value="HIDDEN">隐藏</el-radio-button>
            </el-radio-group>
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button @click="paidDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="paidDialog.saving" @click="submitPaid">保存</el-button>
      </template>
    </el-dialog>

    <!-- 反馈处理弹窗 -->
    <el-dialog v-model="handleDialog.visible" :title="`处理反馈：${handleDialog.title}`" width="min(480px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="处理状态">
          <el-select v-model="handleDialog.status" style="width: 100%">
            <el-option label="处理中" value="PROCESSING" />
            <el-option label="已解决" value="RESOLVED" />
            <el-option label="已驳回" value="REJECTED" />
            <el-option label="已关闭" value="CLOSED" />
          </el-select>
        </el-form-item>
        <el-form-item label="回复内容"><el-input v-model="handleDialog.reply" type="textarea" :rows="4" maxlength="5000" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="handleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="handleDialog.saving" @click="submitHandle">保存</el-button>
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

.filter-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.hint {
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.pager {
  margin-top: 12px;
  justify-content: center;
}

.word-list {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.form-row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 12px;
}
</style>
