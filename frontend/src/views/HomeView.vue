<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import * as extras from '@/api/extras'
import type { NoticeItem } from '@/api/extras'
import { fetchServices } from '@/api/portal'
import type { ServiceCategory, ServiceLink } from '@/api/portal'
import { fetchHealth } from '@/api/system'
import ServiceIcon from '@/components/ServiceIcon.vue'

const router = useRouter()

const health = ref<'checking' | 'up' | 'down'>('checking')
const services = ref<ServiceLink[]>([])
const servicesError = ref('')
const activeCategory = ref<'ALL' | ServiceCategory>('ALL')
const notices = ref<NoticeItem[]>([])
const fastNews = ref<NoticeItem[]>([])
const noticeLoading = ref(true)
const noticeDialog = reactive({ visible: false, loading: false, item: null as NoticeItem | null })
const NOTICE_REFRESH_MS = 5 * 60 * 1000
let noticeTimer: ReturnType<typeof setInterval> | undefined

const CATEGORY_LABEL: Record<ServiceCategory, string> = {
  CAMPUS: '校园服务',
  TOOL: '实用工具',
  DEV: '开发工具',
}
const CATEGORY_ORDER: ServiceCategory[] = ['CAMPUS', 'TOOL', 'DEV']

// 服务卡封面配色（参考 MiniMax 模型卡：渐变封面 + 大字标识）
const ART_PALETTES: Array<[string, string]> = [
  ['#0d9488', '#22d3ee'],
  ['#2563eb', '#60a5fa'],
  ['#7c3aed', '#a78bfa'],
  ['#db2777', '#fb7185'],
  ['#0891b2', '#67e8f9'],
  ['#4f46e5', '#818cf8'],
  ['#059669', '#6ee7b7'],
  ['#d97706', '#fcd34d'],
]

// 首页整页横向翻页：顺序为「常用服务 | Hero 主视觉（初始页） | 校园资讯」
const STAGE_PAGE_COUNT = 3
const HERO_PAGE_INDEX = 1

const stageRef = ref<HTMLElement | null>(null)
const currentPage = ref(HERO_PAGE_INDEX)

interface MixedNews extends NoticeItem {
  kind: 'notice' | 'news'
  kindLabel: string
}

const todayText = new Intl.DateTimeFormat('zh-CN', {
  year: 'numeric',
  month: 'long',
  day: 'numeric',
  weekday: 'long',
}).format(new Date())

const healthText = computed(() => {
  if (health.value === 'up') return '服务运行正常'
  if (health.value === 'down') return '后端服务不可用'
  return '正在检查服务状态…'
})

const serviceTabs = computed<Array<{ value: 'ALL' | ServiceCategory; label: string; count: number }>>(() => {
  const tabs: Array<{ value: 'ALL' | ServiceCategory; label: string; count: number }> = [
    { value: 'ALL', label: '全部', count: services.value.length },
  ]
  for (const category of CATEGORY_ORDER) {
    const count = services.value.filter((s) => s.category === category).length
    if (count > 0) {
      tabs.push({ value: category, label: CATEGORY_LABEL[category], count })
    }
  }
  return tabs
})

const filteredServices = computed(() =>
  activeCategory.value === 'ALL'
    ? services.value
    : services.value.filter((s) => s.category === activeCategory.value),
)

const mixedNews = computed<MixedNews[]>(() => {
  const noticeItems = notices.value.slice(0, 4).map((n) => ({ ...n, kind: 'notice' as const, kindLabel: '通知公告' }))
  const newsItems = fastNews.value.slice(0, 4).map((n) => ({ ...n, kind: 'news' as const, kindLabel: '教务快讯' }))
  const list: MixedNews[] = []
  for (let i = 0; i < Math.max(noticeItems.length, newsItems.length); i++) {
    if (noticeItems[i]) list.push(noticeItems[i])
    if (newsItems[i]) list.push(newsItems[i])
  }
  return list
})

// ---------- 整页左右翻页 ----------
function goStagePage(page: number): void {
  const target = Math.min(Math.max(page, 0), STAGE_PAGE_COUNT - 1)
  currentPage.value = target
  const el = stageRef.value
  if (el) {
    el.scrollTo({ left: target * el.clientWidth, behavior: 'smooth' })
  }
}

function onStageScroll(): void {
  const el = stageRef.value
  if (!el || !el.clientWidth) {
    return
  }
  const page = Math.round(el.scrollLeft / el.clientWidth)
  currentPage.value = Math.min(Math.max(page, 0), STAGE_PAGE_COUNT - 1)
}

function alignStage(): void {
  const el = stageRef.value
  if (el) {
    el.scrollTo({ left: currentPage.value * el.clientWidth, behavior: 'auto' })
  }
}

function onStageKeydown(event: KeyboardEvent): void {
  if (event.key === 'ArrowLeft') {
    event.preventDefault()
    goStagePage(currentPage.value - 1)
  } else if (event.key === 'ArrowRight') {
    event.preventDefault()
    goStagePage(currentPage.value + 1)
  }
}

function serviceStyle(item: ServiceLink): Record<string, string> {
  const palette = ART_PALETTES[Math.abs(item.id) % ART_PALETTES.length]
  return { '--g1': palette[0], '--g2': palette[1] }
}

function splitDate(value?: string): { md: string; y: string } {
  const date = (value || '').slice(0, 10)
  if (!/^\d{4}-\d{2}-\d{2}$/.test(date)) {
    return { md: date || '--', y: '' }
  }
  return { md: date.slice(5), y: date.slice(0, 4) }
}

async function loadServices() {
  try {
    services.value = await fetchServices()
    servicesError.value = ''
  } catch (error) {
    servicesError.value = error instanceof Error ? error.message : '服务入口加载失败'
  }
}

function goNotices(category?: string) {
  router.push({ name: 'notices', query: category ? { category } : {} })
}

async function loadNotices(silent = false): Promise<void> {
  if (!silent) {
    noticeLoading.value = true
  }
  try {
    const [noticePage, newsPage] = await Promise.all([
      extras.fetchNotices({ category: 'JWC', page: 1, size: 4 }),
      extras.fetchNotices({ category: 'JWC_NEWS', page: 1, size: 4 }),
    ])
    notices.value = noticePage.records
    fastNews.value = newsPage.records
  } catch {
    // 首页通知加载失败不打断其他模块
  } finally {
    noticeLoading.value = false
  }
}

async function openNotice(id: number): Promise<void> {
  noticeDialog.visible = true
  noticeDialog.loading = true
  noticeDialog.item = null
  try {
    noticeDialog.item = await extras.fetchNoticeDetail(id)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '通知详情加载失败')
    noticeDialog.visible = false
  } finally {
    noticeDialog.loading = false
  }
}

onMounted(async () => {
  void loadServices()
  void loadNotices()
  // 首页定时刷新教务处通知公告与教务快讯（后端定时爬取后自动发布）
  noticeTimer = setInterval(() => {
    void loadNotices(true)
  }, NOTICE_REFRESH_MS)
  await nextTick()
  // 初始停留在中间的 Hero 主视觉页（左：常用服务，右：校园资讯）
  alignStage()
  window.addEventListener('resize', alignStage)
  window.addEventListener('keydown', onStageKeydown)
  try {
    const info = await fetchHealth()
    health.value = info.status === 'UP' ? 'up' : 'down'
  } catch {
    health.value = 'down'
    ElMessage.error('后端服务暂不可用')
  }
})

onUnmounted(() => {
  if (noticeTimer) {
    clearInterval(noticeTimer)
  }
  window.removeEventListener('resize', alignStage)
  window.removeEventListener('keydown', onStageKeydown)
})
</script>

<template>
  <div class="home">
    <!-- 三页横向整屏翻页：0 常用服务（左） | 1 Hero 主视觉（初始页） | 2 校园资讯（右） -->
    <div ref="stageRef" class="stage" @scroll.passive="onStageScroll">
      <!-- 第 0 页：常用服务（之前的 4 列卡片网格 + 分类筛选） -->
      <section class="stage-page stage-page--services" aria-label="常用服务">
        <div class="container stage-inner">
          <header class="sec-head">
            <span class="sec-tag">SERVICES</span>
            <h2>常用服务</h2>
            <p>校园服务、实用工具与开发工具，一键直达</p>
            <div class="pfilters" role="tablist" aria-label="服务分类">
              <button
                v-for="tab in serviceTabs"
                :key="tab.value"
                type="button"
                role="tab"
                class="pfilter"
                :class="{ 'pfilter--active': activeCategory === tab.value }"
                :aria-selected="activeCategory === tab.value"
                @click="activeCategory = tab.value"
              >
                {{ tab.label }}<sup>{{ tab.count }}</sup>
              </button>
            </div>
          </header>

          <p v-if="servicesError" class="state-text">{{ servicesError }}</p>
          <p v-else-if="services.length === 0" class="state-text">暂无服务入口</p>
          <div v-else class="service-grid">
            <a
              v-for="item in filteredServices"
              :key="item.id"
              class="service-card"
              :style="serviceStyle(item)"
              :href="item.url"
              target="_blank"
              rel="noopener noreferrer"
            >
              <div class="service-card__art">
                <div class="service-card__art-top">
                  <span class="service-card__icon">
                    <ServiceIcon :name="item.name" :url="item.url" :category="item.category" :icon-url="item.iconUrl" />
                  </span>
                  <span class="service-card__cat">{{ CATEGORY_LABEL[item.category] ?? item.category }}</span>
                  <span class="service-card__arrow" aria-hidden="true">↗</span>
                </div>
                <span class="service-card__name" :class="{ 'service-card__name--long': item.name.length > 5 }">
                  {{ item.name }}
                </span>
              </div>
              <div class="service-card__copy">
                <strong>{{ item.name }}</strong>
                <p>{{ item.description || '—' }}</p>
              </div>
            </a>
          </div>
        </div>
      </section>

      <!-- 第 1 页：Hero 主视觉（首次访问主画面，占满一屏） -->
      <section class="stage-page stage-page--hero" aria-label="主视觉">
        <div class="hero__bg" aria-hidden="true">
          <span class="hero__blob hero__blob--a" />
          <span class="hero__blob hero__blob--b" />
          <span class="hero__blob hero__blob--c" />
          <span class="hero__ring" />
        </div>
        <div class="container hero__inner">
          <p class="hero__eyebrow">{{ todayText }}</p>
          <h1 class="hero__title">校园服务与资讯</h1>
          <p class="hero__sub">常用服务与教务处最新通知一站直达，把校园日常收进同一块屏幕。</p>

          <div class="hero-card">
            <div class="hero-card__head">
              <div class="hero-card__heading">
                <span class="hero-card__eyebrow">CAMPUS UPDATES</span>
                <strong>最新通知</strong>
              </div>
              <span class="hero-card__status"><i class="dot" :class="`dot--${health}`" aria-hidden="true" />{{ healthText }}</span>
            </div>
            <button
              v-for="item in notices.slice(0, 3)"
              :key="item.id"
              type="button"
              class="hero-card__row"
              @click="openNotice(item.id)"
            >
              <span class="hero-card__title">{{ item.title }}</span>
              <span class="hero-card__date">{{ splitDate(item.publishTime || item.createdAt).md }}</span>
            </button>
            <p v-if="notices.length === 0" class="hero-card__empty">暂无通知公告</p>
          </div>
        </div>
      </section>

      <!-- 第 2 页：校园资讯（之前的双栏混排列表） -->
      <section class="stage-page stage-page--news" aria-label="校园资讯">
        <div class="container stage-inner">
          <header class="sec-head">
            <span class="sec-tag">UPDATES</span>
            <h2>校园资讯</h2>
            <p>教务处通知公告与教务快讯，定时抓取自动同步</p>
          </header>

          <div v-if="noticeLoading" v-loading="true" class="news-loading" />
          <p v-else-if="mixedNews.length === 0" class="state-text">暂无校园资讯</p>
          <div v-else class="news-grid">
            <button
              v-for="item in mixedNews"
              :key="`${item.kind}-${item.id}`"
              type="button"
              class="news-item"
              @click="openNotice(item.id)"
            >
              <span class="news-item__main">
                <span class="news-item__tag" :class="`news-item__tag--${item.kind}`">{{ item.kindLabel }}</span>
                <strong class="news-item__title">{{ item.title }}</strong>
                <span class="news-item__meta">
                  {{ item.publishTime || item.createdAt?.slice(0, 10) || '-' }}
                  <span class="news-item__more">了解更多 ›</span>
                </span>
              </span>
              <span class="news-item__art" :class="`news-item__art--${item.kind}`" aria-hidden="true">
                <svg v-if="item.kind === 'notice'" viewBox="0 0 48 48" width="40" height="40" fill="none">
                  <rect x="10" y="6" width="28" height="36" rx="4" fill="#fff" fill-opacity=".9" />
                  <rect x="16" y="15" width="16" height="3" rx="1.5" fill="#0d9488" />
                  <rect x="16" y="22" width="16" height="3" rx="1.5" fill="#5eead4" />
                  <rect x="16" y="29" width="10" height="3" rx="1.5" fill="#5eead4" />
                </svg>
                <svg v-else viewBox="0 0 48 48" width="40" height="40" fill="none">
                  <path d="M8 22v8a3 3 0 0 0 3 3h4l14 8V11L15 19h-4a3 3 0 0 0-3 3Z" fill="#fff" fill-opacity=".9" />
                  <path d="M34 18c2.6 1.6 4 4 4 7s-1.4 5.4-4 7" stroke="#fff" stroke-width="3" stroke-linecap="round" />
                  <circle cx="39" cy="14" r="2.4" fill="#e0e7ff" />
                </svg>
              </span>
            </button>
          </div>

          <div class="news-all">
            <button type="button" class="pill-btn" @click="goNotices()">查看全部资讯 ›</button>
          </div>
        </div>
      </section>
    </div>

    <!-- 整页翻页控制：左右箭头 + 底部胶囊导航 -->
    <button
      type="button"
      class="stage-arrow stage-arrow--left"
      :disabled="currentPage === 0"
      :title="currentPage === HERO_PAGE_INDEX ? '上一页：常用服务' : '上一页'"
      aria-label="上一页"
      @click="goStagePage(currentPage - 1)"
    >
      ‹
    </button>
    <button
      type="button"
      class="stage-arrow stage-arrow--right"
      :disabled="currentPage === STAGE_PAGE_COUNT - 1"
      :title="currentPage === HERO_PAGE_INDEX ? '下一页：校园资讯' : '下一页'"
      aria-label="下一页"
      @click="goStagePage(currentPage + 1)"
    >
      ›
    </button>

    <el-dialog v-model="noticeDialog.visible" :title="noticeDialog.item?.title || '通知详情'" width="min(720px, 94vw)">
      <div v-loading="noticeDialog.loading" class="notice-detail">
        <template v-if="noticeDialog.item">
          <p class="notice-detail__meta">
            {{ extras.NOTICE_CATEGORY_LABEL[noticeDialog.item.category] ?? noticeDialog.item.category }}
            · {{ noticeDialog.item.publishTime || noticeDialog.item.createdAt?.slice(0, 10) }}
            <a v-if="noticeDialog.item.originalUrl" :href="noticeDialog.item.originalUrl" target="_blank" rel="noopener noreferrer">查看原文</a>
          </p>
          <div class="notice-detail__body" v-html="noticeDialog.item.contentHtml || '<p>暂无正文</p>'" />
          <div v-if="extras.parseAttachments(noticeDialog.item).length > 0" class="notice-detail__attachments">
            <strong>附件</strong>
            <ul>
              <li v-for="(att, idx) in extras.parseAttachments(noticeDialog.item)" :key="idx">
                <a :href="att.url" target="_blank" rel="noopener noreferrer">{{ att.name }}</a>
              </li>
            </ul>
          </div>
        </template>
      </div>
    </el-dialog>
  </div>
</template>

<style scoped>
.home {
  --home-accent: #0d9488;
  --home-accent-dark: #0f766e;
  --el-color-primary: #0d9488;
  --el-color-primary-dark-2: #0f766e;
  background: #ffffff;
}

/* ---------- 整页横向翻页容器 ---------- */
.stage {
  display: flex;
  height: 100vh;
  height: 100svh;
  overflow-x: auto;
  overflow-y: hidden;
  scroll-snap-type: x mandatory;
  scrollbar-width: none;
  -ms-overflow-style: none;
}

.stage::-webkit-scrollbar {
  display: none;
}

.stage-page {
  flex: 0 0 100%;
  width: 100%;
  height: 100%;
  min-width: 0;
  overflow-y: auto;
  scroll-snap-align: start;
  scroll-snap-stop: always;
  box-sizing: border-box;
  scrollbar-width: none;
}

.stage-page::-webkit-scrollbar {
  display: none;
}

.stage-inner {
  display: flex;
  flex-direction: column;
  justify-content: center;
  min-height: 100%;
  box-sizing: border-box;
  padding-top: calc(var(--campus-header-height) + 8px);
  padding-bottom: 108px;
}

.stage-page--services {
  background: linear-gradient(180deg, #eef5f8 0%, #ffffff 40%);
}

.stage-page--news {
  background: #ffffff;
}

.stage-page--news .stage-inner {
  padding-top: calc(var(--campus-header-height) + 2px);
  padding-bottom: 98px;
}

/* ---------- Hero 主视觉页（中间页，占满一屏） ---------- */
.stage-page--hero {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  overflow: hidden;
  padding: calc(var(--campus-header-height) + 24px) 0 88px;
  background: linear-gradient(155deg, #63b9d0 0%, #7aa5ef 48%, #a294f0 100%);
  color: #ffffff;
}

.hero__bg {
  position: absolute;
  inset: 0;
  pointer-events: none;
}

.hero__blob {
  position: absolute;
  border-radius: 50%;
  filter: blur(60px);
}

.hero__blob--a {
  width: 520px;
  height: 520px;
  top: -180px;
  left: -120px;
  background: rgba(255, 255, 255, 0.45);
}

.hero__blob--b {
  width: 480px;
  height: 480px;
  right: -140px;
  top: 60px;
  background: rgba(146, 233, 255, 0.55);
}

.hero__blob--c {
  width: 560px;
  height: 360px;
  left: 50%;
  bottom: -220px;
  transform: translateX(-50%);
  background: rgba(255, 255, 255, 0.4);
}

.hero__ring {
  position: absolute;
  width: 640px;
  height: 640px;
  left: 50%;
  top: 58%;
  transform: translate(-50%, -50%);
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.28);
  box-shadow:
    0 0 0 70px rgba(255, 255, 255, 0.05),
    0 0 0 140px rgba(255, 255, 255, 0.04);
}

.hero__inner {
  position: relative;
  z-index: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
}

.hero__eyebrow {
  margin: 0 0 18px;
  padding: 5px 14px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.3);
  background: rgba(255, 255, 255, 0.14);
  font-size: 14.4px;
  letter-spacing: 0.04em;
  color: rgba(255, 255, 255, 0.92);
}

.hero__title {
  margin: 0 0 14px;
  font-family: 'Noto Serif SC', 'Source Han Serif SC', 'Songti SC', 'STSong', 'SimSun', Georgia, serif;
  font-size: clamp(48px, 6vw, 86.4px);
  font-weight: 700;
  line-height: 1.12;
  letter-spacing: 0.04em;
  color: #ffffff;
  text-shadow: 0 4px 30px rgba(15, 40, 80, 0.22);
}

.hero__sub {
  margin: 0 0 34px;
  max-width: 620px;
  font-size: 19.2px;
  line-height: 1.7;
  color: rgba(255, 255, 255, 0.9);
}

/* 玻璃态最新通知卡片 */
.hero-card {
  width: min(100%, 680px);
  padding: 18px 22px 12px;
  border-radius: 20px;
  background: rgba(255, 255, 255, 0.72);
  border: 1px solid rgba(255, 255, 255, 0.75);
  box-shadow: 0 24px 60px rgba(20, 50, 100, 0.22);
  backdrop-filter: blur(22px);
  text-align: left;
  color: #0f172a;
}

.hero-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 8px;
}

.hero-card__heading {
  display: flex;
  align-items: baseline;
  gap: 10px;
}

.hero-card__eyebrow {
  font-size: 12px;
  font-weight: 600;
  letter-spacing: 0.12em;
  color: #0d9488;
}

.hero-card__heading strong {
  font-size: 18px;
  font-weight: 600;
  color: #0f172a;
}

.hero-card__status {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.8);
  border: 1px solid #e2e8f0;
  font-size: 13.2px;
  color: #64748b;
  white-space: nowrap;
}

.hero-card__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  width: 100%;
  padding: 11px 2px;
  border: none;
  border-top: 1px solid rgba(15, 23, 42, 0.07);
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.hero-card__title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 16.2px;
  color: #273244;
  transition: color 0.15s ease;
}

.hero-card__date {
  flex-shrink: 0;
  font-size: 14.4px;
  color: #94a3b8;
  font-variant-numeric: tabular-nums;
}

.hero-card__row:hover .hero-card__title {
  color: #0d9488;
}

.hero-card__empty {
  margin: 12px 0;
  font-size: 15.6px;
  color: #94a3b8;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #94a3b8;
}

.dot--up {
  background: #22c55e;
}

.dot--down {
  background: #ef4444;
}

/* ---------- 通用区块标题 ---------- */
.sec-head {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  margin-bottom: 22px;
}

.sec-tag {
  margin-bottom: 8px;
  font-size: 13.2px;
  font-weight: 600;
  letter-spacing: 0.16em;
  color: #0d9488;
}

.sec-head h2 {
  margin: 0 0 8px;
  font-size: clamp(28.8px, 3vw, 38.4px);
  font-weight: 700;
  letter-spacing: -0.01em;
  color: #0f172a;
}

.sec-head p {
  margin: 0;
  font-size: 16.8px;
  color: #64748b;
}

.pfilters {
  display: flex;
  flex-wrap: wrap;
  justify-content: center;
  gap: 8px;
  margin-top: 18px;
}

.pfilter {
  padding: 6px 16px;
  border-radius: 999px;
  border: 1px solid #e2e8f0;
  background: #ffffff;
  color: #475569;
  font-size: 15.6px;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    color 0.15s ease,
    background-color 0.15s ease;
}

.pfilter sup {
  margin-left: 3px;
  font-size: 12px;
  opacity: 0.65;
  font-variant-numeric: tabular-nums;
}

.pfilter:hover {
  border-color: #5eead4;
  color: #0f766e;
}

.pfilter--active {
  background: #0d9488;
  border-color: #0d9488;
  color: #ffffff;
}

.pfilter--active:hover {
  color: #ffffff;
}

.state-text {
  margin: 0;
  padding: 24px 0;
  text-align: center;
  color: #8792a6;
  font-size: 15.6px;
}

/* ---------- 常用服务卡片（4 列网格） ---------- */
.service-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.service-card {
  display: flex;
  flex-direction: column;
  padding: 8px;
  border-radius: 20px;
  background: #ffffff;
  border: 1px solid #edf0f5;
  box-shadow: 0 2px 10px rgba(15, 23, 42, 0.04);
  transition:
    transform 0.22s cubic-bezier(0.22, 1, 0.36, 1),
    box-shadow 0.22s ease,
    border-color 0.22s ease;
}

.service-card:hover {
  transform: translateY(-5px);
  border-color: rgba(13, 148, 136, 0.3);
  box-shadow: 0 18px 40px rgba(15, 23, 42, 0.12);
}

.service-card__art {
  position: relative;
  display: flex;
  align-items: flex-end;
  height: 150px;
  padding: 16px;
  border-radius: 14px;
  overflow: hidden;
  background:
    radial-gradient(circle at 86% 18%, rgba(255, 255, 255, 0.42), transparent 36%),
    radial-gradient(circle at 12% 92%, rgba(255, 255, 255, 0.26), transparent 44%),
    linear-gradient(135deg, var(--g1), var(--g2));
  color: #ffffff;
}

.service-card__art::after {
  content: '';
  position: absolute;
  right: -36px;
  bottom: -48px;
  width: 150px;
  height: 150px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.28);
  box-shadow: 0 0 0 24px rgba(255, 255, 255, 0.07);
}

.service-card__art-top {
  position: absolute;
  top: 12px;
  left: 12px;
  right: 14px;
  display: flex;
  align-items: center;
  gap: 8px;
  z-index: 1;
}

.service-card__icon {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 36px;
  height: 36px;
  padding: 2px;
  border-radius: 11px;
  background: rgba(255, 255, 255, 0.94);
  border: 1px solid rgba(255, 255, 255, 0.5);
  box-shadow: 0 4px 12px rgba(15, 40, 80, 0.12);
  color: #0f766e;
  transition: transform 0.2s ease;
}

.service-card:hover .service-card__icon {
  transform: scale(1.06);
}

.service-card__cat {
  padding: 2px 9px;
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.18);
  border: 1px solid rgba(255, 255, 255, 0.26);
  font-size: 12.6px;
  color: rgba(255, 255, 255, 0.94);
}

.service-card__arrow {
  margin-left: auto;
  font-size: 18px;
  color: rgba(255, 255, 255, 0.9);
  transition: transform 0.2s ease;
}

.service-card:hover .service-card__arrow {
  transform: translate(2px, -2px);
}

.service-card__name {
  position: relative;
  z-index: 1;
  font-family: 'Noto Serif SC', 'Source Han Serif SC', 'Songti SC', 'STSong', 'SimSun', Georgia, serif;
  font-size: 33.6px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: 0.02em;
  text-shadow: 0 2px 14px rgba(0, 0, 0, 0.16);
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.service-card__name--long {
  font-size: 25.2px;
  letter-spacing: 0;
}

.service-card__copy {
  padding: 10px 8px 6px;
}

.service-card__copy strong {
  display: block;
  font-size: 19.2px;
  font-weight: 600;
  color: #0f172a;
}

.service-card__copy p {
  margin: 4px 0 0;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 15px;
  line-height: 1.55;
  color: #64748b;
}

/* ---------- 校园资讯（两列研究式列表） ---------- */
.news-loading {
  min-height: 240px;
}

.news-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 4px 48px;
  min-height: 120px;
}

.news-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
  padding: 10px 6px;
  border: none;
  border-bottom: 1px solid #f0f3f8;
  background: transparent;
  text-align: left;
  cursor: pointer;
}

.news-item__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1;
}

.news-item__tag {
  align-self: flex-start;
  margin-bottom: 5px;
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 13.2px;
}

.news-item__tag--notice {
  background: #ccfbf1;
  color: #0f766e;
}

.news-item__tag--news {
  background: #e0e7ff;
  color: #4338ca;
}

.news-item__title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 17.4px;
  font-weight: 600;
  line-height: 1.45;
  color: #1e293b;
  transition: color 0.15s ease;
}

.news-item__meta {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 6px;
  font-size: 14.4px;
  color: #94a3b8;
  font-variant-numeric: tabular-nums;
}

.news-item__more {
  color: #0d9488;
  opacity: 0;
  transform: translateX(-4px);
  transition:
    opacity 0.15s ease,
    transform 0.15s ease;
}

.news-item:hover .news-item__title {
  color: #0d9488;
}

.news-item:hover .news-item__more {
  opacity: 1;
  transform: translateX(0);
}

.news-item__art {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 68px;
  height: 60px;
  flex-shrink: 0;
  border-radius: 14px;
  transform: rotate(-3deg);
  transition:
    transform 0.25s ease,
    box-shadow 0.25s ease;
}

.news-item:hover .news-item__art {
  transform: rotate(0deg) translateY(-2px);
  box-shadow: 0 10px 22px rgba(15, 23, 42, 0.12);
}

.news-item__art--notice {
  background: linear-gradient(140deg, #14b8a6, #67e8f9);
}

.news-item__art--news {
  background: linear-gradient(140deg, #6366f1, #c084fc);
}

.news-all {
  display: flex;
  justify-content: center;
  margin-top: 12px;
}

.pill-btn {
  padding: 8px 22px;
  border-radius: 999px;
  border: 1px solid #dbe2ec;
  background: #ffffff;
  color: #334155;
  font-size: 15.6px;
  cursor: pointer;
  transition:
    border-color 0.15s ease,
    color 0.15s ease,
    box-shadow 0.15s ease;
}

.pill-btn:hover {
  border-color: #0d9488;
  color: #0f766e;
  box-shadow: 0 4px 14px rgba(13, 148, 136, 0.14);
}

/* ---------- 整页翻页控制 ---------- */
.stage-arrow {
  position: fixed;
  top: 50%;
  transform: translateY(-50%);
  z-index: 15;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 48px;
  padding: 0 0 3px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.7);
  background: rgba(255, 255, 255, 0.88);
  backdrop-filter: blur(12px);
  color: #334155;
  font-size: 31.2px;
  line-height: 1;
  cursor: pointer;
  box-shadow: 0 10px 28px rgba(15, 23, 42, 0.16);
  transition:
    background-color 0.16s ease,
    color 0.16s ease,
    box-shadow 0.16s ease,
    opacity 0.16s ease;
}

.stage-arrow--left {
  left: 22px;
}

.stage-arrow--right {
  right: 22px;
}

.stage-arrow:hover:not(:disabled) {
  background: #0d9488;
  border-color: #0d9488;
  color: #ffffff;
  box-shadow: 0 10px 26px rgba(13, 148, 136, 0.32);
}

.stage-arrow:disabled {
  opacity: 0.3;
  cursor: default;
  box-shadow: none;
}

/* ---------- 详情弹窗 ---------- */
.notice-detail__meta {
  margin: 0 0 12px;
  color: var(--el-text-color-secondary);
  font-size: 15.6px;
}

.notice-detail__meta a {
  margin-left: 8px;
  color: var(--el-color-primary);
}

.notice-detail__body :deep(img) {
  max-width: 100%;
  height: auto;
}

.notice-detail__attachments {
  margin-top: 16px;
  font-size: 16.8px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 1024px) {
  .service-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 860px) {
  .news-grid {
    grid-template-columns: 1fr;
    gap: 0;
  }

  .news-item {
    padding: 18px 2px;
  }

  .news-item__more {
    opacity: 1;
    transform: none;
  }
}

@media (max-width: 640px) {
  .stage-inner {
    justify-content: flex-start;
    padding-top: calc(var(--campus-header-height) + 24px);
    padding-bottom: 84px;
  }

  .stage-page--hero {
    padding: calc(var(--campus-header-height) + 44px) 0 84px;
  }

  .hero__sub {
    font-size: 16.8px;
  }

  .hero-card {
    padding: 14px 14px 8px;
  }

  .hero-card__eyebrow {
    display: none;
  }

  .news-item__art {
    width: 68px;
    height: 62px;
  }

  .stage-arrow {
    width: 38px;
    height: 38px;
    font-size: 24px;
  }

  .stage-arrow--left {
    left: 8px;
  }

  .stage-arrow--right {
    right: 8px;
  }
}

@media (max-width: 520px) {
  .service-grid {
    grid-template-columns: 1fr;
  }
}
</style>
