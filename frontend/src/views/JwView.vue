<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as jwApi from '@/api/jw'
import type { JwCourse, JwExam, JwGrade, JwGradeSort, JwStatus, JwTerm } from '@/api/jw'
import { useUserStore } from '@/stores/user'
import { formatDateTime } from '@/utils/format'
import { sectionTimeRange } from '@/utils/sections'

const router = useRouter()
const userStore = useUserStore()

const WEEKDAYS = ['', '周一', '周二', '周三', '周四', '周五', '周六', '周日']
const ASSESSMENT_LABEL: Record<string, string> = { EXAM: '考试', ASSESS: '考查', OTHER: '其他', UNDECIDED: '未定' }
const WEEK_TYPE_LABEL: Record<string, string> = { ALL: '周', ODD: '单周', EVEN: '双周' }

const status = ref<JwStatus | null>(null)
const statusLoading = ref(false)
const term = ref<JwTerm | null>(null)
const activeTab = ref<'grades' | 'timetable' | 'exams'>('grades')

// ---------- 学期列表 ----------
function termName(xnm: number, xqm: number): string {
  const semester = xqm === 3 ? '第一学期' : xqm === 12 ? '第二学期' : xqm === 16 ? '第三学期' : `第${xqm}学期`
  return `${xnm}-${xnm + 1} ${semester}`
}

function buildTerms(current: JwTerm): JwTerm[] {
  const terms: JwTerm[] = [{ ...current }]
  let xnm = current.xnm
  let xqm = current.xqm
  for (let i = 0; i < 5; i++) {
    if (xqm === 3) {
      xnm -= 1
      xqm = 12
    } else if (xqm === 12) {
      xqm = 3
    } else {
      xqm = 12
    }
    terms.push({ xnm, xqm, name: termName(xnm, xqm) })
  }
  return terms
}

const termOptions = computed<JwTerm[]>(() => (status.value ? buildTerms(status.value.currentTerm) : []))

// ---------- 绑定表单 ----------
const bindForm = reactive({ username: '', password: '', submitting: false })

function initBindForm(): void {
  bindForm.username = userStore.user?.studentNo ?? ''
  bindForm.password = ''
}

async function loadStatus(): Promise<void> {
  statusLoading.value = true
  try {
    status.value = await jwApi.fetchJwStatus()
    if (!term.value) {
      term.value = status.value.currentTerm
    }
    if (status.value.requiresBinding && !status.value.bound) {
      initBindForm()
    }
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '教务状态加载失败')
  } finally {
    statusLoading.value = false
  }
}

const canQuery = computed(() => {
  if (!status.value) {
    return false
  }
  return !status.value.requiresBinding || status.value.bound
})

async function submitBind(): Promise<void> {
  if (!bindForm.password) {
    ElMessage.warning('请输入教务账号密码')
    return
  }
  bindForm.submitting = true
  try {
    status.value = await jwApi.bindJwAccount(bindForm.username.trim(), bindForm.password)
    bindForm.password = ''
    ElMessage.success('教务账号绑定成功')
    await loadTab()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '绑定失败')
  } finally {
    bindForm.submitting = false
  }
}

async function unbind(): Promise<void> {
  try {
    status.value = await jwApi.unbindJwAccount()
    initBindForm()
    grades.value = []
    timetable.value = []
    exams.value = []
    ElMessage.success('已解除教务账号绑定')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '解绑失败')
  }
}

const autoSyncLoading = ref(false)

async function toggleAutoSync(enabled: boolean): Promise<void> {
  autoSyncLoading.value = true
  try {
    status.value = await jwApi.setJwAutoSync(enabled)
    ElMessage.success(enabled ? '已开启每日自动更新考试安排' : '已关闭自动更新')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '设置失败')
  } finally {
    autoSyncLoading.value = false
  }
}

// ---------- 数据加载 ----------
const grades = ref<JwGrade[]>([])
const timetable = ref<JwCourse[]>([])
const exams = ref<JwExam[]>([])
const gradeSort = ref<JwGradeSort>('')
const dataLoading = ref(false)
const dataError = ref('')

const termParams = computed(() => (term.value ? { xnm: term.value.xnm, xqm: term.value.xqm } : {}))

const gradeGroups = computed(() => {
  const map = new Map<string, JwGrade[]>()
  for (const item of grades.value) {
    const key = item.termName || '未知学期'
    if (!map.has(key)) {
      map.set(key, [])
    }
    map.get(key)!.push(item)
  }
  return Array.from(map.entries()).map(([name, items]) => ({ name, items }))
})

const timetableGroups = computed(() => {
  const map = new Map<number, JwCourse[]>()
  for (const item of timetable.value) {
    if (!map.has(item.weekday)) {
      map.set(item.weekday, [])
    }
    map.get(item.weekday)!.push(item)
  }
  return Array.from(map.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([weekday, items]) => ({
      weekday,
      label: WEEKDAYS[weekday] ?? `星期${weekday}`,
      items: items.sort((a, b) => a.startSection - b.startSection),
    }))
})

async function loadTab(): Promise<void> {
  if (!canQuery.value) {
    return
  }
  dataLoading.value = true
  dataError.value = ''
  try {
    if (activeTab.value === 'grades') {
      grades.value = await jwApi.fetchJwGrades({ ...termParams.value, sort: gradeSort.value })
    } else if (activeTab.value === 'timetable') {
      timetable.value = await jwApi.fetchJwTimetable(termParams.value)
    } else {
      exams.value = await jwApi.fetchJwExams(termParams.value)
    }
  } catch (error) {
    dataError.value = error instanceof Error ? error.message : '教务数据加载失败'
  } finally {
    dataLoading.value = false
  }
}

function onTabChange(): void {
  void loadTab()
}

function onTermChange(): void {
  void loadTab()
}

const importing = ref<'exams' | 'timetable' | ''>('')

async function importExams(): Promise<void> {
  importing.value = 'exams'
  try {
    const result = await jwApi.importJwExams()
    ElMessage.success(
      result.imported > 0
        ? `已导入 ${result.imported} 条考试安排到事务日历`
        : '没有可导入的考试安排（可能已导入或与已有考试时间冲突）',
    )
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '导入失败')
  } finally {
    importing.value = ''
  }
}

async function importTimetable(): Promise<void> {
  importing.value = 'timetable'
  try {
    const result = await jwApi.importJwTimetable()
    ElMessage.success(`已导入 ${result.imported} 门课程到我的课程表，可在日历中查看`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '导入失败')
  } finally {
    importing.value = ''
  }
}

function formatWeeks(course: JwCourse): string {
  const type = WEEK_TYPE_LABEL[course.weekType] ?? ''
  const range = course.startWeek === course.endWeek ? `${course.startWeek}周` : `${course.startWeek}-${course.endWeek}周`
  return course.weekType === 'ODD' || course.weekType === 'EVEN' ? `${range}（${type}）` : range
}

onMounted(async () => {
  await loadStatus()
  if (status.value && (!status.value.requiresBinding || status.value.bound)) {
    await loadTab()
  }
})
</script>

<template>
  <div class="page">
    <div class="container">
      <header class="head">
        <div>
          <h1>教务查询</h1>
          <p>查询本人成绩、课表与考试安排，并可一键导入到我的课程表与事务日历。</p>
        </div>
        <el-button link type="primary" @click="router.push({ name: 'calendar' })">前往日历 ›</el-button>
      </header>

      <!-- 状态与绑定 -->
      <section v-loading="statusLoading" class="status-card">
        <template v-if="status">
          <div class="status-row">
            <div class="status-info">
              <el-tag :type="status.mode === 'mock' ? 'info' : 'success'" effect="plain">
                {{ status.mode === 'mock' ? '模拟教务模式（示例数据）' : '正方 V9 教务' }}
              </el-tag>
              <template v-if="status.requiresBinding">
                <el-tag v-if="status.bound" type="success">已绑定</el-tag>
                <el-tag v-else type="warning">未绑定</el-tag>
                <span v-if="status.bound && status.sessionExpireAt" class="muted">
                  会话有效期至 {{ status.sessionExpireAt }}
                </span>
              </template>
              <span v-else class="muted">开发/演示环境无需绑定账号</span>
            </div>
            <div class="status-actions">
              <span class="muted">考试安排每日自动更新</span>
              <el-switch
                :model-value="status.autoSync"
                :loading="autoSyncLoading"
                :disabled="status.requiresBinding && !status.bound"
                @change="(v: string | number | boolean) => toggleAutoSync(Boolean(v))"
              />
              <span v-if="status.lastSyncAt" class="muted">最近同步：{{ status.lastSyncAt }}</span>
              <el-button v-if="status.requiresBinding && status.bound" link type="danger" @click="unbind">
                解除绑定
              </el-button>
            </div>
          </div>

          <!-- 绑定表单：仅正方真实模式且未绑定时显示 -->
          <div v-if="status.requiresBinding && !status.bound" class="bind-box">
            <h3>绑定教务账号</h3>
            <p class="bind-tip">
              仅用于本次登录教务系统换取会话，<strong>不会保存你的教务密码</strong>；会话 Cookie 加密存储并在过期后失效。
            </p>
            <el-form label-position="top" class="bind-form" @submit.prevent="submitBind">
              <el-form-item label="教务账号（学号）">
                <el-input v-model="bindForm.username" maxlength="32" placeholder="请输入教务学号" />
              </el-form-item>
              <el-form-item label="教务密码">
                <el-input
                  v-model="bindForm.password"
                  type="password"
                  show-password
                  maxlength="128"
                  placeholder="请输入教务系统登录密码"
                  @keyup.enter="submitBind"
                />
              </el-form-item>
              <el-button type="primary" :loading="bindForm.submitting" @click="submitBind">绑定并查询</el-button>
            </el-form>
          </div>
        </template>
      </section>

      <template v-if="canQuery">
        <div class="toolbar">
          <el-tabs v-model="activeTab" class="tabs" @tab-change="onTabChange">
            <el-tab-pane label="成绩查询" name="grades" />
            <el-tab-pane label="课表查询" name="timetable" />
            <el-tab-pane label="考试安排" name="exams" />
          </el-tabs>
          <el-select v-model="term" value-key="name" style="width: 200px" @change="onTermChange">
            <el-option v-for="t in termOptions" :key="t.name" :label="t.name" :value="t" />
          </el-select>
          <el-select
            v-if="activeTab === 'grades'"
            v-model="gradeSort"
            style="width: 160px"
            aria-label="成绩排序"
            @change="loadTab"
          >
            <el-option label="默认排序" value="" />
            <el-option label="成绩从高到低" value="score_desc" />
            <el-option label="成绩从低到高" value="score_asc" />
          </el-select>
        </div>

        <el-alert
          v-if="dataError"
          :title="dataError"
          type="error"
          show-icon
          :closable="false"
          class="data-alert"
        >
          <template #default>
            <el-button size="small" @click="loadTab">重试</el-button>
          </template>
        </el-alert>

        <div v-loading="dataLoading" class="tab-body">
          <!-- 成绩 -->
          <template v-if="activeTab === 'grades'">
            <div v-for="group in gradeGroups" :key="group.name" class="panel">
              <h3 class="panel__title">{{ group.name }}</h3>
              <el-table :data="group.items" empty-text="暂无成绩">
                <el-table-column prop="courseName" label="课程名称" min-width="180" />
                <el-table-column label="学分" width="90">
                  <template #default="{ row }">{{ row.credit ?? '-' }}</template>
                </el-table-column>
                <el-table-column label="成绩" width="100">
                  <template #default="{ row }">
                    <strong>{{ row.score ?? '-' }}</strong>
                  </template>
                </el-table-column>
                <el-table-column label="绩点" width="90">
                  <template #default="{ row }">{{ row.gpa ?? '-' }}</template>
                </el-table-column>
                <el-table-column label="课程性质" width="130">
                  <template #default="{ row }">{{ row.courseType || '-' }}</template>
                </el-table-column>
              </el-table>
            </div>
            <p v-if="!dataLoading && gradeGroups.length === 0 && !dataError" class="empty">暂无成绩数据</p>
          </template>

          <!-- 课表 -->
          <template v-else-if="activeTab === 'timetable'">
            <div class="panel-head">
              <span class="muted">共 {{ timetable.length }} 门课程</span>
              <el-button type="primary" size="small" :loading="importing === 'timetable'" @click="importTimetable">
                导入到我的课程表
              </el-button>
            </div>
            <div v-for="group in timetableGroups" :key="group.weekday" class="panel">
              <h3 class="panel__title">{{ group.label }}</h3>
              <div class="course-list">
                <div v-for="course in group.items" :key="course.jwId" class="course-item">
                  <div class="course-item__time">
                    第 {{ course.startSection }}-{{ course.endSection }} 节
                    <small v-if="sectionTimeRange(course.startSection, course.endSection)">
                      {{ sectionTimeRange(course.startSection, course.endSection) }}
                    </small>
                    <small>{{ formatWeeks(course) }}</small>
                  </div>
                  <div class="course-item__main">
                    <strong>{{ course.name }}</strong>
                    <span class="muted">
                      {{ course.teacher || '教师待定' }} · {{ course.location || '地点待定' }}
                    </span>
                  </div>
                  <div class="course-item__meta">
                    <el-tag size="small" effect="plain">{{ ASSESSMENT_LABEL[course.assessmentType || ''] || '未定' }}</el-tag>
                    <span class="muted">{{ course.credit ?? '-' }} 学分</span>
                  </div>
                </div>
              </div>
            </div>
            <p v-if="!dataLoading && timetable.length === 0 && !dataError" class="empty">本学期暂无课程</p>
          </template>

          <!-- 考试安排 -->
          <template v-else>
            <div class="panel-head">
              <span class="muted">共 {{ exams.length }} 场考试</span>
              <el-button type="primary" size="small" :loading="importing === 'exams'" @click="importExams">
                导入到事务日历
              </el-button>
            </div>
            <div class="panel">
              <el-table :data="exams" empty-text="暂无考试安排">
                <el-table-column prop="title" label="考试名称" min-width="180" />
                <el-table-column label="类型" width="90">
                  <template #default="{ row }">
                    <el-tag :type="row.eventType === 'MAKEUP' ? 'warning' : 'primary'" size="small">
                      {{ row.eventType === 'MAKEUP' ? '补考' : '考试' }}
                    </el-tag>
                  </template>
                </el-table-column>
                <el-table-column label="考试时间" width="220">
                  <template #default="{ row }">
                    {{ formatDateTime(row.startTime).slice(0, 16) }} ~ {{ formatDateTime(row.endTime).slice(11, 16) }}
                  </template>
                </el-table-column>
                <el-table-column label="地点" width="160">
                  <template #default="{ row }">{{ row.location || '-' }}</template>
                </el-table-column>
                <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
              </el-table>
            </div>
            <p class="muted tip">导入时按教务考试编号幂等更新；与已有考试时间冲突的场次会自动跳过。</p>
          </template>
        </div>
      </template>

      <p v-else-if="status && status.requiresBinding" class="empty">
        请先绑定教务账号后查看成绩、课表与考试安排。
      </p>
    </div>
  </div>
</template>

<style scoped>
.page {
  padding: 24px 0 56px;
}

.head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 14px;
}

.head h1 {
  margin: 0 0 4px;
  font-size: 22px;
}

.head p {
  margin: 0;
  font-size: 13px;
  color: var(--campus-text-secondary);
}

.status-card {
  min-height: 56px;
  padding: 14px 16px;
  margin-bottom: 14px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.status-row {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.status-info,
.status-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.muted {
  font-size: 12px;
  color: var(--campus-text-secondary);
}

.bind-box {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px dashed var(--campus-border);
}

.bind-box h3 {
  margin: 0 0 4px;
  font-size: 15px;
}

.bind-tip {
  margin: 0 0 12px;
  font-size: 12px;
  color: var(--campus-text-secondary);
  line-height: 1.6;
}

.bind-form {
  max-width: 360px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
  padding: 0 16px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.tabs {
  min-width: 260px;
}

.tabs :deep(.el-tabs__header) {
  margin-bottom: 0;
}

.tabs :deep(.el-tabs__nav-wrap::after) {
  display: none;
}

.data-alert {
  margin-bottom: 12px;
}

.tab-body {
  min-height: 120px;
}

.panel {
  margin-bottom: 12px;
  padding: 14px 16px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
}

.panel__title {
  margin: 0 0 10px;
  font-size: 15px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 10px;
}

.course-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.course-item {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--campus-bg);
}

.course-item__time {
  display: flex;
  flex-direction: column;
  min-width: 110px;
  font-size: 13px;
  font-weight: 600;
  color: var(--campus-primary);
}

.course-item__time small {
  font-weight: 400;
  color: var(--campus-text-secondary);
}

.course-item__main {
  flex: 1;
  min-width: 160px;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.course-item__meta {
  display: flex;
  align-items: center;
  gap: 8px;
}

.empty {
  padding: 20px 0;
  text-align: center;
  font-size: 13px;
  color: var(--campus-text-secondary);
}

.tip {
  margin: 0 4px;
}
</style>
