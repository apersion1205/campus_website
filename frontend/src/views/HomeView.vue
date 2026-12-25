<script setup lang="ts">
import { onMounted, ref } from 'vue'

import { fetchHealth } from '@/api/system'

const health = ref<'checking' | 'up' | 'down'>('checking')

const features = [
  { title: '常用服务聚合', desc: '教务系统、融合门户、DeepSeek、GitHub 等常用入口集中展示，一键直达。' },
  { title: '竞赛与事务日历', desc: '竞赛日历、考试与个人日程、课程表三种视图自由叠加，假期与工作日清晰着色。' },
  { title: '课程资料库', desc: '按课程沉淀 Markdown 笔记与附件，支持资源分享、全文搜索、评分评论与审核。' },
  { title: '站内信', desc: '用户之间私信交流与文件互传，管理员可一键群发公告，消息实时提醒。' },
  { title: '树洞社区', desc: '匿名发布动态、点赞评论，前台匿名、后台可追溯，营造轻松自由的讨论氛围。' },
  { title: '教务数据查询', desc: '成绩、课表、考试安排集中查看，考试安排自动进入事务日历。' },
]

const services = [
  { name: '教务系统', desc: '教学管理信息服务平台（正方 V9）', url: 'https://jwglxxfwpt.hebeu.edu.cn/xtgl/login_slogin.html' },
  { name: '教务处', desc: '通知公告与教学管理规定', url: 'https://jiaowu.hebeu.edu.cn/' },
  { name: '融合门户', desc: '河北工程大学融合门户', url: 'https://portal.hebeu.edu.cn/' },
  { name: 'DeepSeek', desc: 'AI 助手', url: 'https://chat.deepseek.com/' },
  { name: 'GitHub', desc: '代码托管与开源社区', url: 'https://github.com/' },
  { name: 'Gitee', desc: '国内代码托管平台', url: 'https://gitee.com/' },
]

onMounted(async () => {
  try {
    const info = await fetchHealth()
    health.value = info.status === 'UP' ? 'up' : 'down'
  } catch {
    health.value = 'down'
  }
})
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
          <el-button type="primary" size="large" @click="$router.push({ name: 'login' })">
            统一身份认证登录
          </el-button>
          <el-button size="large" tag="a" href="#features">了解功能</el-button>
        </div>
        <div class="hero__status">
          <span class="dot" :class="`dot--${health}`" />
          <span v-if="health === 'checking'">正在检查后端服务状态…</span>
          <span v-else-if="health === 'up'">后端服务运行正常</span>
          <span v-else>后端服务暂不可用（请确认已启动 backend）</span>
        </div>
      </div>
    </section>

    <section id="features" class="section">
      <div class="container">
        <header class="section__header">
          <h2>核心功能</h2>
          <p>一期将上线以下模块，当前处于 M0 项目骨架阶段。</p>
        </header>
        <div class="feature-grid">
          <article v-for="item in features" :key="item.title" class="feature-card">
            <h3>{{ item.title }}</h3>
            <p>{{ item.desc }}</p>
          </article>
        </div>
      </div>
    </section>

    <section class="section section--alt">
      <div class="container">
        <header class="section__header">
          <h2>常用服务入口</h2>
          <p>示例入口，M2 起由管理后台动态维护。</p>
        </header>
        <div class="service-grid">
          <article v-for="item in services" :key="item.name" class="service-card">
            <div class="service-card__body">
              <h3>{{ item.name }}</h3>
              <p>{{ item.desc }}</p>
            </div>
            <el-button type="primary" plain size="small" tag="a" :href="item.url" target="_blank" rel="noopener noreferrer">
              访问
            </el-button>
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

.section__header h2 {
  margin: 0 0 8px;
  font-size: 24px;
}

.section__header p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 14px;
}

.feature-grid,
.service-grid {
  display: grid;
  gap: 16px;
}

.feature-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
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

.service-grid {
  grid-template-columns: repeat(3, minmax(0, 1fr));
}

.service-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 16px 18px;
  border-radius: var(--campus-radius);
  background: var(--campus-bg);
  border: 1px solid var(--campus-border);
}

.service-card__body {
  min-width: 0;
}

.service-card h3 {
  margin: 0 0 4px;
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

@media (max-width: 960px) {
  .feature-grid,
  .service-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}

@media (max-width: 640px) {
  .hero__inner {
    padding: 48px 0 40px;
  }

  .feature-grid,
  .service-grid {
    grid-template-columns: 1fr;
  }

  .section {
    padding: 40px 0;
  }
}
</style>
