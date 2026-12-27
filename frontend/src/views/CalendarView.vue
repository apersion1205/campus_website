<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'

import { adminCreateCompetition } from '@/api/admin'
import { importJwExams, importJwTimetable } from '@/api/jw'
import * as calendarApi from '@/api/calendar'
import type {
  CompetitionType,
  CompetitionView,
  CoursePayload,
  CourseView,
  EventType,
  EventView,
  SchoolCalendarItem,
} from '@/api/calendar'
import { useUserStore } from '@/stores/user'
import { hmOf, monthGrid, monthQueryRange, toDateString } from '@/utils/date'
import { sectionStart } from '@/utils/sections'

const router = useRouter()
const userStore = useUserStore()

const WEEKDAY_NAMES = ['周一', '周二', '周三', '周四', '周五', '周六', '周日']
const SECTIONS = Array.from({ length: 10 }, (_, i) => i + 1)
const COURSE_SECTIONS = Array.from({ length: 14 }, (_, i) => i + 1)
const ASSESSMENT_LABEL: Record<string, string> = { EXAM: '考试', ASSESS: '考察', OTHER: '其他', UNDECIDED: '未定' }

const now = new Date()
const year = ref(now.getFullYear())
const month = ref(now.getMonth() + 1)
const modes = ref<string[]>(['competition', 'event'])
const showCompetition = computed(() => modes.value.includes('competition'))
const showEvent = computed(() => modes.value.includes('event'))
const showCourse = computed(() => modes.value.includes('course'))
const canManageCompetition = computed(() => userStore.hasPermission('competition:manage'))

const types = ref<CompetitionType[]>([])
const schoolDays = ref<Record<string, SchoolCalendarItem>>({})
const competitions = ref<CompetitionView[]>([])
const events = ref<EventView[]>([])
const courses = ref<CourseView[]>([])
const loading = ref(false)
const currentWeek = ref(1)

const cells = computed(() => monthGrid(year.value, month.value))
const range = computed(() => monthQueryRange(year.value, month.value))
const typeMap = computed(() => new Map(types.value.map((t) => [t.id, t])))

function competitionsOn(date: string): CompetitionView[] {
  return competitions.value.filter(
    (c) => c.startTime.slice(0, 10) <= date && c.endTime.slice(0, 10) >= date,
  )
}

function eventsOn(date: string): EventView[] {
  return events.value.filter((e) => e.startTime.slice(0, 10) === date)
}

function schoolOf(date: string): SchoolCalendarItem | undefined {
  return schoolDays.value[date]
}

function cellClass(cell: { date: string; inMonth: boolean; isToday: boolean }): string[] {
  const school = schoolOf(cell.date)
  return [
    'cell',
    cell.inMonth ? '' : 'cell--out',
    cell.isToday ? 'cell--today' : '',
    school?.dayType === 'HOLIDAY' ? 'cell--holiday' : '',
    school?.dayType === 'WORKDAY' ? 'cell--workday' : '',
  ]
}

async function loadMonth() {
  loading.value = true
  try {
    const { start, end } = range.value
    const startDate = start.slice(0, 10)
    const endDate = end.slice(0, 10)
    const tasks: Promise<void>[] = [
      calendarApi.fetchSchoolCalendar(startDate, endDate).then((list) => {
        const map: Record<string, SchoolCalendarItem> = {}
        list.forEach((item) => (map[item.date] = item))
        schoolDays.value = map
      }),
      calendarApi.fetchCompetitions({ start, end }).then((list) => {
        competitions.value = list
      }),
    ]
    if (userStore.isLoggedIn) {
      tasks.push(
        calendarApi.fetchEvents(start, end).then((list) => {
          events.value = list
        }),
        calendarApi.fetchCourses().then((list) => {
          courses.value = list
        }),
      )
    } else {
      events.value = []
      courses.value = []
    }
    await Promise.all(tasks)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载日历数据失败')
  } finally {
    loading.value = false
  }
}

function prevMonth() {
  if (month.value === 1) {
    year.value -= 1
    month.value = 12
  } else {
    month.value -= 1
  }
}

function nextMonth() {
  if (month.value === 12) {
    year.value += 1
    month.value = 1
  } else {
    month.value += 1
  }
}

function goToday() {
  const today = new Date()
  year.value = today.getFullYear()
  month.value = today.getMonth() + 1
}

function goLogin() {
  router.push({ name: 'login', query: { redirect: '/calendar' } })
}

// ---------- 事务日历 ----------

const eventDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    title: '',
    eventType: 'CUSTOM' as EventType,
    startTime: '',
    endTime: '',
    location: '',
    remark: '',
  },
})

function openCreateEvent(date?: string) {
  const day = date ?? toDateString(new Date())
  eventDialog.editingId = null
  Object.assign(eventDialog.form, {
    title: '',
    eventType: 'CUSTOM',
    startTime: `${day} 09:00:00`,
    endTime: `${day} 11:00:00`,
    location: '',
    remark: '',
  })
  eventDialog.visible = true
}

function openEditEvent(event: EventView) {
  eventDialog.editingId = event.id
  Object.assign(eventDialog.form, {
    title: event.title,
    eventType: event.eventType,
    startTime: event.startTime,
    endTime: event.endTime,
    location: event.location ?? '',
    remark: event.remark ?? '',
  })
  eventDialog.visible = true
}

async function submitEvent() {
  if (!eventDialog.form.title.trim()) {
    ElMessage.warning('请填写事项名称')
    return
  }
  eventDialog.saving = true
  try {
    const payload = { ...eventDialog.form, title: eventDialog.form.title.trim() }
    if (eventDialog.editingId) {
      await calendarApi.updateEvent(eventDialog.editingId, payload)
      ElMessage.success('事项已更新')
    } else {
      await calendarApi.createEvent(payload)
      ElMessage.success('事项已添加')
    }
    eventDialog.visible = false
    await loadMonth()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    eventDialog.saving = false
  }
}

async function removeEvent() {
  if (!eventDialog.editingId) return
  try {
    await ElMessageBox.confirm('确定删除这条事项吗？', '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await calendarApi.deleteEvent(eventDialog.editingId)
    ElMessage.success('已删除')
    eventDialog.visible = false
    await loadMonth()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

async function importExams() {
  try {
    const result = await importJwExams()
    ElMessage.success(result.imported > 0 ? `已导入 ${result.imported} 条考试安排` : '没有可导入的考试安排（可能已导入或时间冲突）')
    await loadMonth()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '导入失败')
  }
}

// ---------- 课程表 ----------

const courseDialog = reactive({
  visible: false,
  saving: false,
  editingId: null as number | null,
  form: {
    name: '',
    teacher: '',
    location: '',
    weekday: 1,
    startSection: 1,
    endSection: 2,
    startWeek: 1,
    endWeek: 16,
    weekType: 'ALL' as CoursePayload['weekType'],
    credit: undefined as number | undefined,
    assessmentType: 'UNDECIDED' as CoursePayload['assessmentType'],
    hours: undefined as number | undefined,
  },
})

function openCreateCourse() {
  courseDialog.editingId = null
  Object.assign(courseDialog.form, {
    name: '',
    teacher: '',
    location: '',
    weekday: 1,
    startSection: 1,
    endSection: 2,
    startWeek: 1,
    endWeek: 16,
    weekType: 'ALL',
    credit: undefined,
    assessmentType: 'UNDECIDED',
    hours: undefined,
  })
  courseDialog.visible = true
}

function openEditCourse(course: CourseView) {
  courseDialog.editingId = course.id
  Object.assign(courseDialog.form, {
    name: course.name,
    teacher: course.teacher ?? '',
    location: course.location ?? '',
    weekday: course.weekday,
    startSection: course.startSection,
    endSection: course.endSection,
    startWeek: course.startWeek,
    endWeek: course.endWeek,
    weekType: course.weekType,
    credit: course.credit,
    assessmentType: course.assessmentType,
    hours: course.hours,
  })
  courseDialog.visible = true
}

async function submitCourse() {
  if (!courseDialog.form.name.trim()) {
    ElMessage.warning('请填写课程名')
    return
  }
  courseDialog.saving = true
  try {
    const payload: CoursePayload = {
      ...courseDialog.form,
      name: courseDialog.form.name.trim(),
      teacher: courseDialog.form.teacher || undefined,
      location: courseDialog.form.location || undefined,
    }
    if (courseDialog.editingId) {
      await calendarApi.updateCourse(courseDialog.editingId, payload)
      ElMessage.success('课程已更新')
    } else {
      await calendarApi.createCourse(payload)
      ElMessage.success('课程已添加')
    }
    courseDialog.visible = false
    courses.value = await calendarApi.fetchCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    courseDialog.saving = false
  }
}

async function removeCourse() {
  if (!courseDialog.editingId) return
  try {
    await ElMessageBox.confirm('确定删除这门课程吗？', '删除确认', { type: 'warning' })
  } catch {
    return
  }
  try {
    await calendarApi.deleteCourse(courseDialog.editingId)
    ElMessage.success('已删除')
    courseDialog.visible = false
    courses.value = await calendarApi.fetchCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

async function importCourses() {
  try {
    const result = await importJwTimetable()
    ElMessage.success(`已导入 ${result.imported} 门课程`)
    courses.value = await calendarApi.fetchCourses()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '导入失败')
  }
}

function weekMatches(course: CourseView, week: number): boolean {
  if (week < course.startWeek || week > course.endWeek) return false
  if (course.weekType === 'ODD') return week % 2 === 1
  if (course.weekType === 'EVEN') return week % 2 === 0
  return true
}

const visibleCourses = computed(() => courses.value.filter((c) => weekMatches(c, currentWeek.value)))

// ---------- 竞赛 ----------

const competitionDialog = reactive({
  visible: false,
  saving: false,
  mode: 'user' as 'user' | 'admin',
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

function openCompetitionDialog(mode: 'user' | 'admin') {
  competitionDialog.mode = mode
  Object.assign(competitionDialog.form, {
    title: '',
    typeId: types.value[0]?.id,
    startTime: `${toDateString(new Date())} 09:00:00`,
    endTime: `${toDateString(new Date())} 18:00:00`,
    location: '',
    registerUrl: '',
    description: '',
  })
  competitionDialog.visible = true
}

async function submitCompetition() {
  const form = competitionDialog.form
  if (!form.title.trim() || !form.typeId) {
    ElMessage.warning('请填写竞赛名称和类型')
    return
  }
  competitionDialog.saving = true
  try {
    const payload = {
      title: form.title.trim(),
      typeId: form.typeId,
      startTime: form.startTime,
      endTime: form.endTime,
      location: form.location || undefined,
      registerUrl: form.registerUrl || undefined,
      description: form.description || undefined,
    }
    if (competitionDialog.mode === 'admin') {
      await adminCreateCompetition(payload)
      ElMessage.success('竞赛已发布')
      await loadMonth()
    } else {
      await calendarApi.submitCompetitionApplication(payload)
      ElMessage.success('已提交，等待管理员审核')
    }
    competitionDialog.visible = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '提交失败')
  } finally {
    competitionDialog.saving = false
  }
}

const competitionDetail = reactive({
  visible: false,
  item: null as CompetitionView | null,
})

function openCompetitionDetail(item: CompetitionView) {
  competitionDetail.item = item
  competitionDetail.visible = true
}

function typeLabel(item: CompetitionView): string {
  return item.typeName || typeMap.value.get(item.typeId)?.name || '竞赛'
}

onMounted(async () => {
  try {
    types.value = await calendarApi.fetchCompetitionTypes()
  } catch {
    types.value = []
  }
  await loadMonth()
})

watch([year, month], () => {
  void loadMonth()
})

watch(
  () => userStore.isLoggedIn,
  () => {
    void loadMonth()
  },
)
</script>

<template>
  <div class="calendar-page">
    <div class="container">
      <header class="toolbar">
        <div class="toolbar__left">
          <el-button-group>
            <el-button aria-label="上个月" @click="prevMonth">‹</el-button>
            <el-button @click="goToday">今天</el-button>
            <el-button aria-label="下个月" @click="nextMonth">›</el-button>
          </el-button-group>
          <h1 class="toolbar__title">{{ year }} 年 {{ month }} 月</h1>
        </div>
        <el-checkbox-group v-model="modes" class="toolbar__modes">
          <el-checkbox value="competition">竞赛日历</el-checkbox>
          <el-checkbox value="event">事务日历</el-checkbox>
          <el-checkbox value="course">课程表</el-checkbox>
        </el-checkbox-group>
      </header>

      <div class="legend">
        <span class="legend__item"><i class="legend__dot legend__dot--holiday" />假期</span>
        <span class="legend__item"><i class="legend__dot legend__dot--workday" />调休工作日</span>
        <span class="legend__item"><i class="legend__dot legend__dot--exam" />考试/补考</span>
        <span class="legend__item"><i class="legend__dot legend__dot--custom" />个人日程</span>
        <span class="legend__item"><i class="legend__dot legend__dot--course" />课程（周课表）</span>
      </div>

      <div class="actions">
        <template v-if="userStore.isLoggedIn">
          <el-button type="primary" plain size="small" @click="openCreateEvent()">添加事项</el-button>
          <el-button plain size="small" @click="importExams">从教务导入考试</el-button>
          <el-button type="primary" size="small" @click="openCompetitionDialog('user')">提交竞赛</el-button>
          <el-button v-if="canManageCompetition" type="success" size="small" @click="openCompetitionDialog('admin')">
            发布竞赛（管理员）
          </el-button>
          <el-button v-if="showCourse" plain size="small" @click="openCreateCourse">添加课程</el-button>
          <el-button v-if="showCourse" plain size="small" @click="importCourses">从教务导入课程</el-button>
        </template>
        <template v-else>
          <span class="actions__hint">登录后可管理个人事务日程、课程表并提交竞赛</span>
          <el-button type="primary" size="small" @click="goLogin">请先登录</el-button>
        </template>
      </div>

      <section v-loading="loading" class="month" aria-label="月历">
        <div class="month__weekdays">
          <div v-for="name in WEEKDAY_NAMES" :key="name" class="month__weekday">{{ name }}</div>
        </div>
        <div class="month__grid">
          <div v-for="cell in cells" :key="cell.date" :class="cellClass(cell)" @dblclick="userStore.isLoggedIn && openCreateEvent(cell.date)">
            <div class="cell__head">
              <span class="cell__day">{{ cell.day }}</span>
              <span v-if="schoolOf(cell.date)?.name" class="cell__school">{{ schoolOf(cell.date)?.name }}</span>
            </div>
            <div class="cell__items">
              <template v-if="showCompetition">
                <button
                  v-for="item in competitionsOn(cell.date)"
                  :key="'c' + item.id"
                  type="button"
                  class="chip chip--competition"
                  :style="{ borderLeftColor: item.typeColor || '#1f5eff' }"
                  :title="`${item.title} · ${typeLabel(item)}`"
                  @click="openCompetitionDetail(item)"
                >
                  <span class="chip__text">{{ item.title }}</span>
                </button>
              </template>
              <template v-if="showEvent && userStore.isLoggedIn">
                <button
                  v-for="event in eventsOn(cell.date)"
                  :key="'e' + event.id"
                  type="button"
                  class="chip"
                  :class="event.eventType === 'CUSTOM' ? 'chip--custom' : 'chip--exam'"
                  :title="`${event.title} ${hmOf(event.startTime)}`"
                  @click="openEditEvent(event)"
                >
                  <span class="chip__time">{{ hmOf(event.startTime) }}</span>
                  <span class="chip__text">{{ event.title }}</span>
                </button>
              </template>
            </div>
          </div>
        </div>
      </section>

      <section v-if="showCourse" class="timetable-section">
        <div class="timetable-section__head">
          <h2>课程表</h2>
          <div v-if="userStore.isLoggedIn" class="timetable-section__week">
            <span>第</span>
            <el-input-number v-model="currentWeek" :min="1" :max="30" size="small" controls-position="right" />
            <span>周</span>
          </div>
        </div>
        <template v-if="userStore.isLoggedIn">
          <p v-if="courses.length === 0" class="empty-tip">暂无课程，点击"添加课程"手动录入，或点击"从教务导入课程"。</p>
          <div v-else class="tt-scroll">
            <div class="tt-grid">
              <div class="tt-corner">节次</div>
              <div v-for="d in 7" :key="'h' + d" class="tt-head">{{ WEEKDAY_NAMES[d - 1] }}</div>
              <template v-for="s in SECTIONS" :key="'r' + s">
                <div class="tt-section-label" :style="{ gridColumn: 1, gridRow: s + 1 }">
                  <span>{{ s }}</span>
                  <small v-if="sectionStart(s)" class="tt-section-time">{{ sectionStart(s) }}</small>
                </div>
                <div
                  v-for="d in 7"
                  :key="'c' + d + '-' + s"
                  class="tt-cell"
                  :style="{ gridColumn: d + 1, gridRow: s + 1 }"
                />
              </template>
              <button
                v-for="course in visibleCourses"
                :key="course.id"
                type="button"
                class="tt-course"
                :style="{
                  gridColumn: course.weekday + 1,
                  gridRow: `${course.startSection + 1} / span ${course.endSection - course.startSection + 1}`,
                }"
                @click="openEditCourse(course)"
              >
                <strong>{{ course.name }}</strong>
                <span v-if="course.location">{{ course.location }}</span>
                <span v-if="course.teacher">{{ course.teacher }}</span>
              </button>
            </div>
          </div>
          <p v-if="courses.length > 0 && visibleCourses.length === 0" class="empty-tip">第 {{ currentWeek }} 周没有课程。</p>
        </template>
        <p v-else class="empty-tip">
          课表仅展示本人课程，
          <el-button link type="primary" @click="goLogin">请先登录</el-button>
          后查看。
        </p>
      </section>
    </div>

    <!-- 事务日历事项弹窗 -->
    <el-dialog v-model="eventDialog.visible" :title="eventDialog.editingId ? '编辑事项' : '添加事项'" width="min(520px, 92vw)">
      <el-form label-width="76px" label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="eventDialog.form.title" maxlength="128" placeholder="如：数据结构 期末考试" />
        </el-form-item>
        <el-form-item label="类型">
          <el-radio-group v-model="eventDialog.form.eventType">
            <el-radio-button value="EXAM">考试</el-radio-button>
            <el-radio-button value="MAKEUP">补考</el-radio-button>
            <el-radio-button value="CUSTOM">日程</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker
            v-model="eventDialog.form.startTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="结束时间" required>
          <el-date-picker
            v-model="eventDialog.form.endTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="地点">
          <el-input v-model="eventDialog.form.location" maxlength="128" />
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="eventDialog.form.remark" maxlength="255" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button v-if="eventDialog.editingId" type="danger" plain @click="removeEvent">删除</el-button>
        <el-button @click="eventDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="eventDialog.saving" @click="submitEvent">保存</el-button>
      </template>
    </el-dialog>

    <!-- 课程弹窗 -->
    <el-dialog v-model="courseDialog.visible" :title="courseDialog.editingId ? '编辑课程' : '添加课程'" width="min(560px, 92vw)">
      <el-form label-position="top">
        <el-form-item label="课程名" required>
          <el-input v-model="courseDialog.form.name" maxlength="128" />
        </el-form-item>
        <div class="form-row">
          <el-form-item label="教师">
            <el-input v-model="courseDialog.form.teacher" maxlength="64" />
          </el-form-item>
          <el-form-item label="地点">
            <el-input v-model="courseDialog.form.location" maxlength="128" />
          </el-form-item>
        </div>
        <div class="form-row form-row--3">
          <el-form-item label="星期">
            <el-select v-model="courseDialog.form.weekday" style="width: 100%">
              <el-option v-for="d in 7" :key="d" :label="WEEKDAY_NAMES[d - 1]" :value="d" />
            </el-select>
          </el-form-item>
          <el-form-item label="开始节次">
            <el-select v-model="courseDialog.form.startSection" style="width: 100%">
              <el-option v-for="s in COURSE_SECTIONS" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
          <el-form-item label="结束节次">
            <el-select v-model="courseDialog.form.endSection" style="width: 100%">
              <el-option v-for="s in COURSE_SECTIONS" :key="s" :label="s" :value="s" />
            </el-select>
          </el-form-item>
        </div>
        <div class="form-row form-row--3">
          <el-form-item label="起始周">
            <el-input-number v-model="courseDialog.form.startWeek" :min="1" :max="30" style="width: 100%" />
          </el-form-item>
          <el-form-item label="结束周">
            <el-input-number v-model="courseDialog.form.endWeek" :min="1" :max="30" style="width: 100%" />
          </el-form-item>
          <el-form-item label="单双周">
            <el-select v-model="courseDialog.form.weekType" style="width: 100%">
              <el-option label="每周" value="ALL" />
              <el-option label="单周" value="ODD" />
              <el-option label="双周" value="EVEN" />
            </el-select>
          </el-form-item>
        </div>
        <div class="form-row form-row--3">
          <el-form-item label="学分">
            <el-input-number v-model="courseDialog.form.credit" :min="0" :max="50" :step="0.5" style="width: 100%" />
          </el-form-item>
          <el-form-item label="考察形式">
            <el-select v-model="courseDialog.form.assessmentType" style="width: 100%">
              <el-option v-for="(label, key) in ASSESSMENT_LABEL" :key="key" :label="label" :value="key" />
            </el-select>
          </el-form-item>
          <el-form-item label="课时">
            <el-input-number v-model="courseDialog.form.hours" :min="0" :max="1000" style="width: 100%" />
          </el-form-item>
        </div>
      </el-form>
      <template #footer>
        <el-button v-if="courseDialog.editingId" type="danger" plain @click="removeCourse">删除</el-button>
        <el-button @click="courseDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="courseDialog.saving" @click="submitCourse">保存</el-button>
      </template>
    </el-dialog>

    <!-- 竞赛申请/发布弹窗 -->
    <el-dialog
      v-model="competitionDialog.visible"
      :title="competitionDialog.mode === 'admin' ? '发布竞赛' : '提交竞赛申请'"
      width="min(560px, 92vw)"
    >
      <el-form label-position="top">
        <el-form-item label="竞赛名称" required>
          <el-input v-model="competitionDialog.form.title" maxlength="128" />
        </el-form-item>
        <el-form-item label="竞赛类型" required>
          <el-select v-model="competitionDialog.form.typeId" style="width: 100%" placeholder="选择类型">
            <el-option v-for="t in types" :key="t.id" :label="t.name" :value="t.id" />
          </el-select>
        </el-form-item>
        <div class="form-row">
          <el-form-item label="开始时间" required>
            <el-date-picker
              v-model="competitionDialog.form.startTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              style="width: 100%"
            />
          </el-form-item>
          <el-form-item label="结束时间" required>
            <el-date-picker
              v-model="competitionDialog.form.endTime"
              type="datetime"
              value-format="YYYY-MM-DD HH:mm:ss"
              style="width: 100%"
            />
          </el-form-item>
        </div>
        <div class="form-row">
          <el-form-item label="地点">
            <el-input v-model="competitionDialog.form.location" maxlength="128" placeholder="线上 / 地点" />
          </el-form-item>
          <el-form-item label="报名链接">
            <el-input v-model="competitionDialog.form.registerUrl" maxlength="512" placeholder="https://..." />
          </el-form-item>
        </div>
        <el-form-item label="简介">
          <el-input v-model="competitionDialog.form.description" type="textarea" :rows="3" maxlength="2000" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="competitionDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="competitionDialog.saving" @click="submitCompetition">
          {{ competitionDialog.mode === 'admin' ? '发布' : '提交申请' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 竞赛详情 -->
    <el-dialog v-model="competitionDetail.visible" :title="competitionDetail.item?.title" width="min(480px, 92vw)">
      <template v-if="competitionDetail.item">
        <div class="detail">
          <p>
            <span class="detail__label">类型</span>
            <el-tag :style="{ borderColor: competitionDetail.item.typeColor, color: competitionDetail.item.typeColor }" effect="plain">
              {{ typeLabel(competitionDetail.item) }}
            </el-tag>
          </p>
          <p><span class="detail__label">时间</span>{{ competitionDetail.item.startTime }} ~ {{ competitionDetail.item.endTime }}</p>
          <p v-if="competitionDetail.item.location"><span class="detail__label">地点</span>{{ competitionDetail.item.location }}</p>
          <p v-if="competitionDetail.item.description" class="detail__desc">{{ competitionDetail.item.description }}</p>
          <p v-if="competitionDetail.item.registerUrl">
            <el-button type="primary" size="small" tag="a" :href="competitionDetail.item.registerUrl" target="_blank" rel="noopener noreferrer">
              前往报名
            </el-button>
          </p>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.calendar-page {
  padding: 24px 0 48px;
}

.toolbar {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 10px;
}

.toolbar__left {
  display: flex;
  align-items: center;
  gap: 12px;
}

.toolbar__title {
  margin: 0;
  font-size: 24px;
}

.toolbar__modes {
  display: flex;
  flex-wrap: wrap;
  gap: 4px 14px;
}

.legend {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  margin-bottom: 10px;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.legend__item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.legend__dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  display: inline-block;
}

.legend__dot--holiday {
  background: #fde2e1;
  border: 1px solid #f87171;
}

.legend__dot--workday {
  background: #fef3c7;
  border: 1px solid #f59e0b;
}

.legend__dot--exam {
  background: #fee2e2;
  border-left: 3px solid #dc2626;
}

.legend__dot--custom {
  background: #dbeafe;
  border-left: 3px solid #2563eb;
}

.legend__dot--course {
  background: #dcfce7;
  border: 1px solid #16a34a;
}

.actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.actions__hint {
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.month {
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  overflow: hidden;
}

.month__weekdays,
.month__grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
}

.month__weekday {
  padding: 8px 6px;
  text-align: center;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
  background: #f8fafc;
  border-bottom: 1px solid var(--campus-border);
}

.cell {
  min-height: 104px;
  padding: 6px;
  border-right: 1px solid var(--campus-border);
  border-bottom: 1px solid var(--campus-border);
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}

.cell:nth-child(7n) {
  border-right: none;
}

.cell--out {
  background: #fafbfc;
  color: #b6bdc9;
}

.cell--holiday {
  background: #fff1f0;
}

.cell--workday {
  background: #fffbeb;
}

.cell--today {
  box-shadow: inset 0 0 0 2px var(--campus-primary);
}

.cell__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 4px;
}

.cell__day {
  font-weight: 600;
  font-size: 15.6px;
  line-height: 20px;
}

.cell--today .cell__day {
  color: var(--campus-primary);
}

.cell__school {
  font-size: 13.2px;
  color: #b91c1c;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.cell--workday .cell__school {
  color: #b45309;
}

.cell__items {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
}

.chip {
  display: flex;
  align-items: center;
  gap: 4px;
  width: 100%;
  padding: 2px 5px;
  border: none;
  border-left: 3px solid #2563eb;
  border-radius: 4px;
  background: #dbeafe;
  font-size: 13.2px;
  line-height: 16px;
  color: #1e3a8a;
  text-align: left;
  cursor: pointer;
  overflow: hidden;
}

.chip:hover {
  filter: brightness(0.96);
}

.chip--custom {
  border-left-color: #2563eb;
  background: #dbeafe;
  color: #1e3a8a;
}

.chip--exam {
  border-left-color: #dc2626;
  background: #fee2e2;
  color: #991b1b;
}

.chip--competition {
  border-left-color: #1f5eff;
  background: #e8f0ff;
  color: #1e3a8a;
}

.chip__time {
  flex-shrink: 0;
  font-variant-numeric: tabular-nums;
  opacity: 0.8;
}

.chip__text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.timetable-section {
  margin-top: 24px;
}

.timetable-section__head {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 10px;
}

.timetable-section__head h2 {
  margin: 0;
  font-size: 21.6px;
}

.timetable-section__week {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.tt-scroll {
  overflow-x: auto;
}

.tt-grid {
  display: grid;
  grid-template-columns: 44px repeat(7, minmax(92px, 1fr));
  grid-template-rows: 32px repeat(10, 52px);
  min-width: 700px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  overflow: hidden;
}

.tt-corner,
.tt-head {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  background: #f8fafc;
  border-bottom: 1px solid var(--campus-border);
}

.tt-head {
  grid-row: 1;
}

.tt-section-label {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 1px;
  line-height: 1.15;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
  background: #f8fafc;
}

.tt-section-time {
  font-size: 10.8px;
  opacity: 0.75;
  font-variant-numeric: tabular-nums;
}

.tt-cell {
  border-top: 1px solid var(--campus-border);
  border-left: 1px solid var(--campus-border);
}

.tt-course {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 2px;
  padding: 4px 6px;
  border: 1px solid #86efac;
  border-left: 3px solid #16a34a;
  border-radius: 6px;
  background: #dcfce7;
  color: #14532d;
  font-size: 14.4px;
  line-height: 1.35;
  text-align: left;
  cursor: pointer;
  overflow: hidden;
}

.tt-course strong {
  font-size: 14.4px;
}

.tt-course span {
  opacity: 0.8;
  font-size: 13.2px;
}

.empty-tip {
  margin: 4px 0;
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

.detail p {
  display: flex;
  align-items: center;
  gap: 10px;
  margin: 0 0 10px;
  font-size: 16.8px;
}

.detail__label {
  flex-shrink: 0;
  width: 36px;
  color: var(--campus-text-secondary);
}

.detail__desc {
  align-items: flex-start;
  white-space: pre-wrap;
}

@media (max-width: 767px) {
  .cell {
    min-height: 76px;
    padding: 4px;
  }

  .cell__school {
    display: none;
  }

  .chip__time {
    display: none;
  }

  .form-row,
  .form-row--3 {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
