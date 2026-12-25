<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { fetchUpcoming } from '@/api/calendar'
import type { EventView } from '@/api/calendar'
import { fetchServices } from '@/api/portal'
import type { ServiceCategory, ServiceLink } from '@/api/portal'
import { fetchHealth } from '@/api/system'
import { useUserStore } from '@/stores/user'
import { hmOf } from '@/utils/date'

const router = useRouter()
const userStore = useUserStore()

const health = ref<'checking' | 'up' | 'down'>('checking')
const services = ref<ServiceLink[]>([])
const servicesError = ref('')
const todos = ref<EventView[]>([])
const todoLoading = ref(false)

const CATEGORY_LABEL: Record<ServiceCategory, string> = {
  CAMPUS: '校园服务',
  TOOL: '实用工具',
  DEV: '开发工具',
}
const CATEGORY_ORDER: ServiceCategory[] = ['CAMPUS', 'TOOL', 'DEV']
const EVENT_TYPE_LABEL: Record<string, string> = { EXAM: '考试', MAKEUP: '补考', CUSTOM: '日程' }

const groupedServices = computed(() =>
  CATEGORY_ORDER.map((category) => ({
    category,
    label: CATEGORY_LABEL[category],
    items: services.value.filter((s) => s.category === category),
  })).filter((group) => group.items.length > 0),
)

const features = [
  { title: '常用服务聚合', desc: '教务系统、融合门户、DeepSeek、GitHub 等常用入口集中展示，一键直达，后台可动态维护。' },
  { title: '竞赛与事务日历', desc: '竞赛日历、考试与个人日程、课程表三种视图自由叠加，假期与调休工作日清晰着色。' },
  { title: '课程资料库', desc: '按课程沉淀 Markdown 笔记与附件，支持资源分享、全文搜索、评分评论与审核。' },
  { title: '站内信', desc: '用户之间私信交流与文件互传，管理员可一键群发公告，消息实时提醒。' },
  { title: '树洞社区', desc: '匿名发布动态、点赞评论，前台匿名、后台可追溯，营造轻松自由的讨论氛围。' },
  { title: '教务数据查询', desc: '成绩、课表、考试安排集中查看，考试安排自动进入事务日历。' },
]

async function loadServices() {
  try {
    services.value = await fetchServices()
    servicesError.value = ''
  } catch (error) {
    servicesError.value = error instanceof Error ? error.message : '服务入口加载失败'
  }
}

async function loadTodos() {
  if (!userStore.isLoggedIn) {
    todos.value = []
    return
  }
  todoLoading.value = true
  try {
    // 主页待办：事务日历中尚未结束的最近 4 条事项（服务端按开始时间升序截取）
    todos.value = await fetchUpcoming(4)
  } catch {
    todos.value = []
  } finally {
    todoLoading.value = false
  }
}

function goCalendar() {
  router.push({ name: 'calendar' })
}

function goLogin() {
  router.push({ name: 'login', query: { redirect: '/' } })
}

onMounted(async () => {
  void loadServices()
  void loadTodos()
  try {
    const info = await fetchHealth()
    health.value = info.status === 'UP' ? 'up' : 'down'
  } catch {
    health.value = 'down'
    ElMessage.error('后端服务暂不可用')
  }
})

watch(
  () => userStore.isLoggedIn,
  () => {
    void loadTodos()
  },
)
</script>

<template>
  <div class="home">
    <section class="hero">
      <div class="container hero__inner">
        <p class="hero__eyebrow">河北工程大学 · 计算机协会</p>
        <h1 class="hero__title">服务同学的校园技术门户</h1>
        <p class="hero__desc">
          常用服务聚合、竞赛与事务日历、课程资料库、站内信与树洞社区，
          一个网站搞定校园学习与交流的日常所需。
        </p>
        <div class="hero__actions">
          <el-button type="primary" size="large" @click="goCalendar">打开日历</el-button>
          <el-button size="large" tag="a" href="#services">常用服务</el-button>
        </div>
        <div class="hero__status">
          <span class="dot" :class="`dot--${health}`" />
          <span v-if="health === 'checking'">正在检查后端服务状态…</span>
          <span v-else-if="health === 'up'">后端服务运行正常</span>
          <span v-else>后端服务暂不可用（请确认已启动 backend）</span>
        </div>
      </div>
    </section>

    <section id="services" class="section">
      <div class="container">
        <header class="section__header">
          <h2>常用服务</h2>
          <p>校园服务、实用工具与开发工具快捷入口</p>
        </header>
        <p v-if="servicesError" class="services-error">{{ servicesError }}</p>
        <p v-else-if="services.length === 0" class="services-empty">暂无服务入口</p>
        <div v-for="group in groupedServices" :key="group.category" class="service-group">
          <h3 class="service-group__title">{{ group.label }}</h3>
          <div class="service-grid">
            <article v-for="item in group.items" :key="item.id" class="service-card">
              <div class="service-card__body">
                <h4>{{ item.name }}</h4>
                <p>{{ item.description || '—' }}</p>
              </div>
              <el-button
                type="primary"
                plain
                size="small"
                tag="a"
                :href="item.url"
                target="_blank"
                rel="noopener noreferrer"
              >
                访问
              </el-button>
            </article>
          </div>
        </div>
      </div>
    </section>

    <section class="section section--alt">
      <div class="container">
        <header class="section__header section__header--row">
          <div>
            <h2>待办事项</h2>
            <p>来自事务日历的最近待办，最多显示 4 条</p>
          </div>
          <el-button v-if="userStore.isLoggedIn" text type="primary" @click="goCalendar">更多 ›</el-button>
        </header>
        <template v-if="!userStore.isLoggedIn">
          <div class="todo-empty">
            <span>登录后查看你的考试安排与个人日程</span>
            <el-button type="primary" size="small" @click="goLogin">请先登录</el-button>
          </div>
        </template>
        <template v-else>
          <p v-if="todoLoading" class="todo-empty">加载中…</p>
          <p v-else-if="todos.length === 0" class="todo-empty">
            暂无待办事项，可在
            <el-button link type="primary" @click="goCalendar">事务日历</el-button>
            中添加或从教务导入。
          </p>
          <ul v-else class="todo-list">
            <li v-for="item in todos" :key="item.id" class="todo-item" @click="goCalendar">
              <span class="todo-item__tag" :class="`todo-item__tag--${item.eventType.toLowerCase()}`">
                {{ EVENT_TYPE_LABEL[item.eventType] ?? '日程' }}
              </span>
              <span class="todo-item__title">{{ item.title }}</span>
              <span class="todo-item__time">{{ item.startTime.slice(5, 10) }} {{ hmOf(item.startTime) }}</span>
            </li>
          </ul>
        </template>
      </div>
    </section>

    <section class="section">
      <div class="container">
        <header class="section__header">
          <h2>核心功能</h2>
          <p>一期将上线以下模块，当前处于 M2 开发阶段</p>
        </header>
        <div class="feature-grid">
          <article v-for="item in features" :key="item.title" class="feature-card">
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </article>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  background:
    radial-gradient(circle at 85% 20%, rgba(31, 94, 255, 0.18), transparent 45%),
    linear-gradient(180deg, #ffffff 0%, #f5f7fb 100%);
  border-bottom: 1px solid var(--campus-border);
}

.hero__inner {
  padding: 72px 0 56px;
  max-width: 860px;
  margin-left: auto;
  margin-right: auto;
  text-align: center;
}

.hero__eyebrow {
  margin: 0 0 12px;
  color: var(--campus-primary);
  font-weight: 600;
  font-size: 14px;
  letter-spacing: 0.08em;
}

.hero__title {
  margin: 0 0 16px;
  font-size: clamp(28px, 5vw, 44px);
  line-height: 1.2;
}

.hero__desc {
  margin: 0 auto 28px;
  max-width: 620px;
  color: var(--campus-text-secondary);
  font-size: 16px;
}

.hero__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 12px;
}

.hero__status {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  margin-top: 26px;
  padding: 6px 14px;
  border-radius: 999px;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  font-size: 13px;
  color: var(--campus-text-secondary);
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: #b8c0cc;
}

.dot--up {
  background: #22c55e;
}

.dot--down {
  background: #ef4444;
}

.section {
  padding: 56px 0;
}

.section--alt {
  background: var(--campus-surface);
  border-top: 1px solid var(--campus-border);
  border-bottom: 1px solid var(--campus-border);
}

.section__header {
  margin-bottom: 28px;
  text-align: center;
}

.section__header--row {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 12px;
  text-align: left;
}

.section__header h2 {
  margin: 0 0 8px;
  font-size: 24px;
}

.section__header p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14px;
}

.services-error,
.services-empty {
  text-align: center;
  color: var(--campus-text-secondary);
  font-size: 14px;
}

.service-group {
  margin-bottom: 22px;
}

.service-group:last-child {
  margin-bottom: 0;
}

.service-group__title {
  margin: 0 0 10px;
  font-size: 15px;
  color: var(--campus-text-secondary);
  font-weight: 600;
}

.service-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 12px;
}

.service-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 15px 16px;
  border-radius: var(--campus-radius);
  background: var(--campus-bg);
  border: 1px solid var(--campus-border);
}

.service-card__body {
  min-width: 0;
}

.service-card h4 {
  margin: 0 0 3px;
  font-size: 15px;
}

.service-card p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 13px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.todo-empty {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 10px;
  margin: 0;
  padding: 18px;
  color: var(--campus-text-secondary);
  font-size: 14px;
  text-align: center;
}

.todo-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.todo-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 14px;
  border: 1px solid var(--campus-border);
  border-radius: 10px;
  cursor: pointer;
  transition: background-color 0.15s ease;
}

.todo-item:hover {
  background: var(--campus-primary-soft);
}

.todo-item__tag {
  flex-shrink: 0;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 12px;
  background: #dbeafe;
  color: #1e40af;
}

.todo-item__tag--exam,
.todo-item__tag--makeup {
  background: #fee2e2;
  color: #991b1b;
}

.todo-item__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 14px;
}

.todo-item__time {
  flex-shrink: 0;
  color: var(--campus-text-secondary);
  font-size: 13px;
  font-variant-numeric: tabular-nums;
}

.feature-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: 16px;
}

.feature-card {
  padding: 22px;
  border-radius: var(--campus-radius);
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  transition:
    transform 0.15s ease,
    box-shadow 0.15s ease;
}

.feature-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 10px 24px rgba(31, 36, 48, 0.08);
}

.feature-card h3 {
  margin: 0 0 8px;
  font-size: 17px;
}

.feature-card p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14px;
}

@media (max-width: 960px) {
  .service-grid,
  .feature-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .hero__inner {
    padding: 48px 0 40px;
  }

  .service-grid,
  .feature-grid {
    grid-template-columns: 1fr;
  }

  .section {
    padding: 40px 0;
  }
}
</style>
