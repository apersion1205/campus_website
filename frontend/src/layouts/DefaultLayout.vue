<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'

import { useNotifyStore } from '@/stores/notify'
import { useUserStore } from '@/stores/user'

interface NavItem {
  label: string
  to?: string
  disabled?: boolean
  badge?: number
}

const baseNavItems: NavItem[] = [
  { label: '首页', to: '/' },
  { label: '日历', to: '/calendar' },
  { label: '教务查询', to: '/jw' },
  { label: '课程资料库', to: '/library' },
  { label: '站内信', to: '/messages' },
  { label: '树洞', to: '/holes' },
  { label: '反馈', to: '/feedback' },
]

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const notifyStore = useNotifyStore()
const drawerVisible = ref(false)

function formatBadge(count: number): string {
  return count > 99 ? '99+' : String(count)
}

// 拥有任意后台权限码的用户显示"管理后台"入口；站内信显示未读角标
const navItems = computed<NavItem[]>(() => {
  const items = baseNavItems.map((item) =>
    item.to === '/messages' && notifyStore.messageUnread > 0
      ? { ...item, badge: notifyStore.messageUnread }
      : item,
  )
  return userStore.permissions.length > 0 ? [...items, { label: '管理后台', to: '/admin' }] : items
})

watch(
  () => route.fullPath,
  () => {
    drawerVisible.value = false
  },
)

function goLogin() {
  drawerVisible.value = false
  router.push({ name: 'login', query: { redirect: route.fullPath } })
}

function handleLogout() {
  void (async () => {
    await userStore.logout()
    router.push({ name: 'home' })
  })()
}

watch(
  () => userStore.isLoggedIn,
  (loggedIn) => {
    if (loggedIn) {
      notifyStore.connect()
    } else {
      notifyStore.disconnect()
    }
  },
)

onMounted(() => {
  if (userStore.isLoggedIn) {
    notifyStore.connect()
    if (!userStore.user) {
      void userStore.loadMe().catch(() => {
        // 令牌失效时由 http 拦截器统一处理
      })
    }
  }
})
</script>

<template>
  <div class="layout">
    <header class="header">
      <div class="container header__inner">
        <router-link to="/" class="brand" aria-label="返回首页">
          <span class="brand__badge">协</span>
          <span class="brand__text">
            <strong>计算机协会</strong>
            <small>河北工程大学</small>
          </span>
        </router-link>

        <nav class="nav" aria-label="主导航">
          <template v-for="item in navItems" :key="item.label">
            <router-link v-if="item.to" :to="item.to" class="nav__item" active-class="nav__item--active">
              {{ item.label }}
              <span v-if="item.badge" class="nav__badge">{{ formatBadge(item.badge) }}</span>
            </router-link>
            <span v-else class="nav__item nav__item--disabled" :title="`${item.label}（后续里程碑开放）`">
              {{ item.label }}
            </span>
          </template>
        </nav>

        <div class="actions">
          <template v-if="userStore.isLoggedIn">
            <span class="actions__name">{{ userStore.user?.nickname ?? '已登录用户' }}</span>
            <el-button size="small" @click="handleLogout">退出</el-button>
          </template>
          <el-button v-else type="primary" size="small" @click="goLogin">登录</el-button>
          <button
            class="menu-toggle"
            type="button"
            aria-label="打开导航菜单"
            @click="drawerVisible = true"
          >
            <span />
            <span />
            <span />
          </button>
        </div>
      </div>
    </header>

    <main class="main">
      <router-view />
    </main>

    <footer class="footer">
      <div class="container footer__inner">
        <span>© 2026 河北工程大学计算机协会</span>
        <span class="footer__meta">campus_website · 学生项目</span>
      </div>
    </footer>

    <el-drawer v-model="drawerVisible" direction="ltr" size="260px" title="导航">
      <nav class="drawer-nav" aria-label="移动端导航">
        <template v-for="item in navItems" :key="item.label">
          <router-link v-if="item.to" :to="item.to" class="drawer-nav__item">
            {{ item.label }}
            <span v-if="item.badge" class="nav__badge">{{ formatBadge(item.badge) }}</span>
          </router-link>
          <span v-else class="drawer-nav__item drawer-nav__item--disabled">
            {{ item.label }}（后续开放）
          </span>
        </template>
      </nav>
      <template #footer>
        <div class="drawer-footer">
          <el-button v-if="!userStore.isLoggedIn" type="primary" style="width: 100%" @click="goLogin">
            统一身份认证登录
          </el-button>
          <el-button v-else style="width: 100%" @click="handleLogout">退出登录</el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.layout {
  display: flex;
  flex-direction: column;
  min-height: 100%;
}

.header {
  position: sticky;
  top: 0;
  z-index: 20;
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  border-bottom: 1px solid var(--campus-border);
}

.header__inner {
  display: flex;
  align-items: center;
  gap: 24px;
  height: var(--campus-header-height);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.brand__badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  background: var(--campus-primary);
  color: #fff;
  font-weight: 700;
  font-size: 16px;
}

.brand__text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand__text strong {
  font-size: 15px;
}

.brand__text small {
  font-size: 11px;
  color: var(--campus-text-secondary);
}

.nav {
  display: flex;
  align-items: center;
  gap: 4px;
  flex: 1;
  min-width: 0;
}

.nav__item {
  padding: 6px 12px;
  border-radius: 8px;
  font-size: 14px;
  color: var(--campus-text-secondary);
  white-space: nowrap;
  transition:
    background-color 0.15s ease,
    color 0.15s ease;
}

.nav__item:hover {
  background: var(--campus-primary-soft);
  color: var(--campus-primary);
}

.nav__badge {
  display: inline-block;
  min-width: 18px;
  margin-left: 4px;
  padding: 0 5px;
  border-radius: 9px;
  background: #ef4444;
  color: #fff;
  font-size: 11px;
  font-weight: 600;
  line-height: 18px;
  text-align: center;
}

.nav__item--active {
  color: var(--campus-primary);
  background: var(--campus-primary-soft);
  font-weight: 600;
}

.nav__item--disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.nav__item--disabled:hover {
  background: transparent;
  color: var(--campus-text-secondary);
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  flex-shrink: 0;
}

.actions__name {
  font-size: 14px;
  color: var(--campus-text-secondary);
}

.menu-toggle {
  display: none;
  flex-direction: column;
  justify-content: center;
  gap: 4px;
  width: 36px;
  height: 36px;
  padding: 0 8px;
  border: 1px solid var(--campus-border);
  border-radius: 8px;
  background: #fff;
  cursor: pointer;
}

.menu-toggle span {
  display: block;
  height: 2px;
  border-radius: 2px;
  background: var(--campus-text);
}

.main {
  flex: 1;
}

.footer {
  border-top: 1px solid var(--campus-border);
  background: var(--campus-surface);
  color: var(--campus-text-secondary);
  font-size: 13px;
}

.footer__inner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 18px 0;
}

.footer__meta {
  opacity: 0.8;
}

.drawer-nav {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.drawer-nav__item {
  padding: 10px 12px;
  border-radius: 8px;
  font-size: 15px;
}

.drawer-nav__item--disabled {
  color: var(--campus-text-secondary);
  opacity: 0.6;
}

@media (max-width: 960px) {
  .nav {
    display: none;
  }

  .menu-toggle {
    display: flex;
  }

  .actions__name {
    display: none;
  }
}
</style>
