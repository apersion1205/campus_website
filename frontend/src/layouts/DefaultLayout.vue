<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { updateProfile } from '@/api/auth'
import { fetchImportantUnreadAnnouncements, markAnnouncementRead, type AnnouncementItem } from '@/api/messages'
import LoginPanel from '@/components/LoginPanel.vue'
import { useNotifyStore } from '@/stores/notify'
import { useUserStore } from '@/stores/user'
import { resolveLoginRedirect } from '@/utils/redirect'

interface NavItem {
  label: string
  to?: string
  disabled?: boolean
  badge?: number
}

// 顶栏仅保留四个主导航；站内信、反馈、管理后台统一收在右上角用户菜单中
const baseNavItems: NavItem[] = [
  { label: '首页', to: '/' },
  { label: '教务查询', to: '/jw' },
  { label: '课程资料库', to: '/library' },
  { label: '树洞', to: '/holes' },
]

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()
const notifyStore = useNotifyStore()
const drawerVisible = ref(false)
const loginDialogVisible = ref(false)
const loginRedirect = ref('/')

function handleUserCommand(command: string) {
  switch (command) {
    case 'profile':
      void router.push({ name: 'profile' })
      break
    case 'messages':
      void router.push({ name: 'messages' })
      break
    case 'feedback':
      void router.push({ name: 'feedback' })
      break
    case 'admin':
      void router.push({ name: 'admin-dashboard' })
      break
    case 'logout':
      handleLogout()
      break
  }
}

// 首次登录且未绑定 QQ 号时，提示绑定 QQ 号以便下次直接凭 QQ 号登录
const QQ_BIND_PROMPT_KEY = 'campus_qq_bind_prompted'
const bindQqVisible = ref(false)
const bindQqValue = ref('')
const bindQqSaving = ref(false)

// 重要公告强制弹窗：登录后拉取未读重要公告并逐条确认
const importantVisible = ref(false)
const importantQueue = ref<AnnouncementItem[]>([])
const importantSubmitting = ref(false)

async function checkImportantAnnouncements(): Promise<void> {
  if (!userStore.isLoggedIn) {
    importantVisible.value = false
    importantQueue.value = []
    return
  }
  try {
    const list = await fetchImportantUnreadAnnouncements()
    if (list.length > 0 && importantQueue.value.length === 0) {
      importantQueue.value = list
      importantVisible.value = true
    }
  } catch {
    // 重要公告加载失败不影响页面
  }
}

async function acknowledgeImportant(): Promise<void> {
  const current = importantQueue.value[0]
  if (!current) {
    importantVisible.value = false
    return
  }
  importantSubmitting.value = true
  try {
    await markAnnouncementRead(current.id)
    await notifyStore.refreshUnread()
    importantQueue.value = importantQueue.value.slice(1)
    importantVisible.value = importantQueue.value.length > 0
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  } finally {
    importantSubmitting.value = false
  }
}

function maybePromptBindQq(): void {
  const user = userStore.user
  if (!user || user.qq) return
  if (sessionStorage.getItem(QQ_BIND_PROMPT_KEY)) return
  sessionStorage.setItem(QQ_BIND_PROMPT_KEY, '1')
  bindQqValue.value = ''
  bindQqVisible.value = true
}

async function submitBindQq(): Promise<void> {
  const user = userStore.user
  if (!user) return
  const qq = bindQqValue.value.trim()
  if (!/^[1-9][0-9]{4,10}$/.test(qq)) {
    ElMessage.warning('QQ 号应为 5-11 位数字且不以 0 开头')
    return
  }
  bindQqSaving.value = true
  try {
    await updateProfile({ nickname: user.nickname, qq, signature: user.signature })
    await userStore.loadMe()
    ElMessage.success('QQ 号绑定成功，下次可使用 QQ 邮箱验证码登录')
    bindQqVisible.value = false
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : 'QQ 号绑定失败')
  } finally {
    bindQqSaving.value = false
  }
}
// 首页为登录前后共同的落地页；主导航与移动端菜单仅对已登录用户展示
const isHomePage = computed(() => route.name === 'home')
// 首页顶栏叠加在沉浸式 Hero 上：滚动前透明白字，滚动后恢复常规白底
const homeScrolled = ref(false)

function onWindowScroll(): void {
  homeScrolled.value = window.scrollY > 32
}

function formatBadge(count: number): string {
  return count > 99 ? '99+' : String(count)
}

const navItems = computed<NavItem[]>(() => baseNavItems)

watch(
  () => route.fullPath,
  () => {
    drawerVisible.value = false
  },
)

function openLoginDialog(redirect?: unknown) {
  loginRedirect.value = resolveLoginRedirect(redirect)
  loginDialogVisible.value = true
}

function goLogin() {
  drawerVisible.value = false
  // 所有页面统一在首页弹窗登录；非首页保留原目标页，登录后返回
  if (route.name === 'home') {
    openLoginDialog(route.query.redirect)
    return
  }
  router.push({ name: 'login', query: { redirect: route.fullPath } })
}

// 处理 /login 重定向带来的 query：login=1 自动弹窗，ssoError 提示统一身份认证失败
function consumeLoginQuery() {
  const wantsLogin = route.query.login !== undefined
  const ssoError = route.query.ssoError
  if (typeof ssoError === 'string' && ssoError) {
    ElMessage.error(ssoError)
  }
  if (wantsLogin && !userStore.isLoggedIn) {
    openLoginDialog(route.query.redirect)
  }
  if (wantsLogin || ssoError !== undefined) {
    const query = { ...route.query }
    delete query.login
    delete query.ssoError
    delete query.redirect
    void router.replace({ path: route.path, query, hash: route.hash })
  }
}

function onLoginSuccess() {
  loginDialogVisible.value = false
  const target = resolveLoginRedirect(loginRedirect.value)
  if (target !== route.fullPath) {
    void router.replace(target)
  }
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
      importantVisible.value = false
      importantQueue.value = []
    }
  },
)

watch(
  () => userStore.user,
  (user) => {
    if (user) {
      maybePromptBindQq()
      void checkImportantAnnouncements()
    }
  },
)

let unsubscribeAnnouncement: (() => void) | null = null

onMounted(() => {
  if (userStore.isLoggedIn) {
    notifyStore.connect()
    if (!userStore.user) {
      void userStore.loadMe().then(() => {
        maybePromptBindQq()
        void checkImportantAnnouncements()
      }).catch(() => {
        // 令牌失效时由 http 拦截器统一处理
      })
    } else {
      maybePromptBindQq()
      void checkImportantAnnouncements()
    }
  }
  unsubscribeAnnouncement = notifyStore.onAnnouncement(() => {
    void checkImportantAnnouncements()
  })
  onWindowScroll()
  window.addEventListener('scroll', onWindowScroll, { passive: true })
  consumeLoginQuery()
})

watch(
  () => [route.query.login, route.query.ssoError, route.query.redirect],
  () => {
    if (route.query.login !== undefined || route.query.ssoError !== undefined) {
      consumeLoginQuery()
    }
  },
)

onUnmounted(() => {
  unsubscribeAnnouncement?.()
  window.removeEventListener('scroll', onWindowScroll)
})
</script>

<template>
  <div class="layout">
    <header
      class="header"
      :class="{ 'header--home': isHomePage, 'header--home-scrolled': isHomePage && homeScrolled }"
    >
      <div class="container header__inner">
        <nav v-if="userStore.isLoggedIn" class="nav" aria-label="主导航">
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
            <el-dropdown trigger="click" placement="bottom-end" @command="handleUserCommand">
              <button type="button" class="actions__user" title="个人菜单">
                <el-avatar :size="28" :src="userStore.user?.avatarUrl || undefined" class="actions__avatar">
                  {{ (userStore.user?.nickname || '同').slice(0, 1) }}
                </el-avatar>
                <span class="actions__name">{{ userStore.user?.nickname ?? '已登录用户' }}</span>
                <span class="actions__caret" aria-hidden="true">▾</span>
              </button>
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="profile">个人资料</el-dropdown-item>
                  <el-dropdown-item command="messages">
                    站内信
                    <span v-if="notifyStore.messageUnread > 0" class="menu-badge">{{ formatBadge(notifyStore.messageUnread) }}</span>
                  </el-dropdown-item>
                  <el-dropdown-item command="feedback">反馈</el-dropdown-item>
                  <el-dropdown-item v-if="userStore.permissions.length > 0" command="admin">管理后台</el-dropdown-item>
                  <el-dropdown-item divided command="logout">退出</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </template>
          <button v-else type="button" class="login-btn" @click="goLogin">
            <span>登录</span>
            <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true">
              <path d="M5 12h14" />
              <path d="m13 6 6 6-6 6" />
            </svg>
          </button>
          <button
            v-if="userStore.isLoggedIn"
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

    <footer v-if="!isHomePage" class="footer">
      <div class="container footer__inner">
        <span>© 2026</span>
      </div>
    </footer>

    <el-dialog v-model="loginDialogVisible" title="登录" width="min(520px, 94vw)" destroy-on-close>
      <LoginPanel :redirect="loginRedirect" @success="onLoginSuccess" />
    </el-dialog>

    <el-dialog v-model="bindQqVisible" title="绑定 QQ 号，下次使用 QQ 邮箱验证码登录" width="min(500px, 94vw)">
      <p class="bind-qq-tip">
        绑定 QQ 号后，下次登录无需再输入正方教务账号密码，只需输入 QQ 号并填写发送到 QQ号@qq.com 的邮箱验证码即可登录。
        请填写本人真实可用的 QQ 号。
      </p>
      <el-input
        v-model="bindQqValue"
        maxlength="11"
        inputmode="numeric"
        placeholder="请输入 5-11 位 QQ 号"
        @keyup.enter="submitBindQq"
      />
      <template #footer>
        <el-button @click="bindQqVisible = false">暂不绑定</el-button>
        <el-button type="primary" :loading="bindQqSaving" @click="submitBindQq">绑定</el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="importantVisible"
      :title="importantQueue[0]?.title || '重要公告'"
      width="min(620px, 94vw)"
      :close-on-click-modal="false"
      :close-on-press-escape="false"
      :show-close="false"
    >
      <template v-if="importantQueue[0]">
        <p class="important-ann-meta">
          <el-tag size="small" type="danger" effect="dark">重要公告</el-tag>
          {{ importantQueue[0].senderNickname || '管理员' }} · {{ importantQueue[0].createdAt }}
        </p>
        <p class="important-ann-content">{{ importantQueue[0].content }}</p>
      </template>
      <template #footer>
        <el-button type="primary" :loading="importantSubmitting" @click="acknowledgeImportant">我已知晓</el-button>
      </template>
    </el-dialog>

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
  transition:
    background-color 0.2s ease,
    border-color 0.2s ease;
}

/* 首页：顶栏固定叠加在 Hero 上，滚动后恢复白底 */
.header--home {
  position: fixed;
  left: 0;
  right: 0;
  background: transparent;
  backdrop-filter: none;
  border-bottom-color: transparent;
}

.header--home.header--home-scrolled {
  background: rgba(255, 255, 255, 0.92);
  backdrop-filter: blur(8px);
  border-bottom-color: var(--campus-border);
}

.header--home:not(.header--home-scrolled) .actions__name {
  color: #ffffff;
}

.header--home:not(.header--home-scrolled) .actions__caret {
  color: #ffffff;
}

.actions__caret {
  color: var(--campus-text-secondary);
  font-size: 12px;
  line-height: 1;
}

.menu-badge {
  display: inline-block;
  margin-left: 8px;
  padding: 0 6px;
  border-radius: 9px;
  background: #ef4444;
  color: #ffffff;
  font-size: 12px;
  line-height: 18px;
}

/* 首页已登录时在透明顶栏上展示主导航：白字 + 半透明高亮 */
.header--home:not(.header--home-scrolled) .nav__item {
  color: rgba(255, 255, 255, 0.92);
}

.header--home:not(.header--home-scrolled) .nav__item:hover,
.header--home:not(.header--home-scrolled) .nav__item--active {
  background: rgba(255, 255, 255, 0.2);
  color: #ffffff;
}

.header--home:not(.header--home-scrolled) .login-btn {
  background: #ffffff;
  color: #0f172a;
  box-shadow: 0 6px 20px rgba(15, 40, 80, 0.18);
}

.header--home:not(.header--home-scrolled) .login-btn:hover {
  background: #f8fafc;
  box-shadow: 0 10px 26px rgba(15, 40, 80, 0.24);
}

.header--home.header--home-scrolled .login-btn {
  background: #0d9488;
  box-shadow: 0 6px 18px rgba(13, 148, 136, 0.24);
}

.header--home.header--home-scrolled .login-btn:hover {
  background: #0f766e;
}

.header__inner {
  display: flex;
  align-items: center;
  gap: 24px;
  height: var(--campus-header-height);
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
  font-size: 16.8px;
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
  font-size: 13.2px;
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
  margin-left: auto;
}

.login-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 36px;
  padding: 0 18px;
  border: none;
  border-radius: 999px;
  background: var(--campus-primary);
  color: #ffffff;
  font-size: 16.2px;
  font-weight: 600;
  cursor: pointer;
  transition:
    background-color 0.16s ease,
    transform 0.16s ease,
    box-shadow 0.16s ease;
}

.login-btn:hover {
  transform: translateY(-1px);
  box-shadow: 0 8px 20px rgba(31, 94, 255, 0.26);
}

.login-btn svg {
  transition: transform 0.16s ease;
}

.login-btn:hover svg {
  transform: translateX(2px);
}

@media (max-width: 960px) {
  .login-btn {
    height: 34px;
    padding: 0 15px;
  }
}

.actions__name {
  font-size: 16.8px;
  color: var(--campus-text-secondary);
}

.bind-qq-tip {
  margin: 0 0 14px;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
  line-height: 1.6;
}

.important-ann-meta {
  display: flex;
  align-items: center;
  gap: 8px;
  margin: 0 0 10px;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.important-ann-content {
  margin: 0;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
  line-height: 1.75;
  font-size: 16.8px;
}

.actions__user {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 0;
  border: none;
  background: transparent;
  cursor: pointer;
}

.actions__user:hover .actions__name {
  color: var(--campus-primary);
}

.actions__avatar {
  flex-shrink: 0;
  background: var(--campus-primary);
  color: #ffffff;
  font-size: 15.6px;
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
  font-size: 15.6px;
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
  font-size: 18px;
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
