import { createRouter, createWebHistory } from 'vue-router'

import { getAccessToken } from '@/api/http'
import DefaultLayout from '@/layouts/DefaultLayout.vue'
import { useUserStore } from '@/stores/user'

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes: [
    {
      path: '/',
      component: DefaultLayout,
      children: [
        {
          path: '',
          name: 'home',
          component: () => import('@/views/HomeView.vue'),
          meta: { title: '首页' },
        },
        {
          // 不再提供独立登录页：统一回到首页并自动弹出登录对话框
          path: 'login',
          name: 'login',
          redirect: (to) => ({ name: 'home', query: { ...to.query, login: '1' } }),
        },
        {
          path: 'calendar',
          name: 'calendar',
          component: () => import('@/views/CalendarView.vue'),
          meta: { title: '日历', requiresAuth: true },
        },
        {
          path: 'library',
          name: 'library',
          component: () => import('@/views/LibraryView.vue'),
          meta: { title: '课程资料库', requiresAuth: true },
        },
        {
          path: 'library/courses/:id',
          name: 'course-detail',
          component: () => import('@/views/CourseDetailView.vue'),
          meta: { title: '课程详情', requiresAuth: true },
        },
        {
          path: 'library/materials/:id',
          name: 'material-detail',
          component: () => import('@/views/MaterialDetailView.vue'),
          meta: { title: '资料详情', requiresAuth: true },
        },
        {
          path: 'library/platforms',
          name: 'platforms',
          component: () => import('@/views/PlatformsView.vue'),
          meta: { title: '学习平台', requiresAuth: true },
        },
        {
          path: 'library/notices',
          name: 'notices',
          component: () => import('@/views/NoticesView.vue'),
          meta: { title: '通知公告', requiresAuth: true },
        },
        {
          path: 'jw',
          name: 'jw',
          component: () => import('@/views/JwView.vue'),
          meta: { title: '教务查询', requiresAuth: true },
        },
        {
          path: 'messages',
          name: 'messages',
          component: () => import('@/views/MessagesView.vue'),
          meta: { title: '站内信', requiresAuth: true },
        },
        {
          path: 'holes',
          name: 'holes',
          component: () => import('@/views/HolesView.vue'),
          meta: { title: '树洞', requiresAuth: true },
        },
        {
          path: 'feedback',
          name: 'feedback',
          component: () => import('@/views/FeedbackView.vue'),
          meta: { title: '反馈与举报', requiresAuth: true },
        },
        {
          path: 'profile',
          name: 'profile',
          component: () => import('@/views/ProfileView.vue'),
          meta: { title: '个人资料', requiresAuth: true },
        },
        {
          path: 'users/:id',
          name: 'user-profile',
          component: () => import('@/views/UserProfileView.vue'),
          meta: { title: '个人主页', requiresAuth: true },
        },
      ],
    },
    {
      path: '/admin',
      component: DefaultLayout,
      children: [
        {
          path: '',
          component: () => import('@/layouts/AdminLayout.vue'),
          children: [
            { path: '', redirect: '/admin/dashboard' },
            {
              path: 'dashboard',
              name: 'admin-dashboard',
              component: () => import('@/views/admin/AdminDashboardView.vue'),
              meta: { title: '仪表盘', requiresAuth: true, permission: 'dashboard:view' },
            },
            {
              path: 'users',
              name: 'admin-users',
              component: () => import('@/views/admin/AdminUsersView.vue'),
              meta: { title: '用户管理', requiresAuth: true, permission: 'user:manage' },
            },
            {
              path: 'holidays',
              name: 'admin-holidays',
              component: () => import('@/views/admin/AdminHolidaysView.vue'),
              meta: { title: '校历管理', requiresAuth: true, permission: 'calendar:holiday:manage' },
            },
            {
              path: 'competitions',
              name: 'admin-competitions',
              component: () => import('@/views/admin/AdminCompetitionsView.vue'),
              meta: { title: '竞赛管理', requiresAuth: true, permission: 'competition:manage' },
            },
            {
              path: 'competition-applications',
              name: 'admin-competition-applications',
              component: () => import('@/views/admin/AdminApplicationsView.vue'),
              meta: { title: '竞赛申请审核', requiresAuth: true, permission: 'competition:review' },
            },
            {
              path: 'library',
              name: 'admin-library',
              component: () => import('@/views/admin/AdminLibraryView.vue'),
              meta: { title: '资料库管理', requiresAuth: true, permission: 'material:review' },
            },
            {
              path: 'notices',
              name: 'admin-notices',
              component: () => import('@/views/admin/AdminNoticesView.vue'),
              meta: { title: '通知与平台', requiresAuth: true, permission: 'notice:manage' },
            },
            {
              path: 'announcements',
              name: 'admin-announcements',
              component: () => import('@/views/admin/AdminAnnouncementsView.vue'),
              meta: { title: '公告群发', requiresAuth: true, permission: 'announcement:publish' },
            },
            {
              path: 'holes',
              name: 'admin-holes',
              component: () => import('@/views/admin/AdminHolesView.vue'),
              meta: { title: '树洞管理', requiresAuth: true, permission: 'hole:moderate' },
            },
            {
              path: 'operation-logs',
              name: 'admin-operation-logs',
              component: () => import('@/views/admin/AdminOperationLogsView.vue'),
              meta: { title: '操作日志', requiresAuth: true, permission: 'operation-log:view' },
            },
            {
              path: 'services',
              name: 'admin-services',
              component: () => import('@/views/admin/AdminServicesView.vue'),
              meta: { title: '服务入口管理', requiresAuth: true, permission: 'service:manage' },
            },
          ],
        },
      ],
    },
    {
      path: '/auth/callback',
      name: 'auth-callback',
      component: () => import('@/views/AuthCallbackView.vue'),
      meta: { title: '登录中' },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
      meta: { title: '页面不存在' },
    },
  ],
  scrollBehavior: () => ({ top: 0 }),
})

router.beforeEach(async (to) => {
  // 首页为登录后落地页，保持停留；除首页、登录页、认证回调外的页面均需登录
  const requiresAuth = to.matched.some((record) => record.meta.requiresAuth)
  if (requiresAuth && !getAccessToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  const requiredPermissions = to.matched
    .map((record) => record.meta.permission)
    .filter((permission): permission is string => typeof permission === 'string')
  if (requiresAuth && requiredPermissions.length > 0) {
    const userStore = useUserStore()
    if (!userStore.user) {
      try {
        await userStore.loadMe()
      } catch {
        return { name: 'login', query: { redirect: to.fullPath } }
      }
    }
    if (requiredPermissions.some((permission) => !userStore.hasPermission(permission))) {
      return { name: 'home' }
    }
  }
  return true
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  document.title = title || '校园门户'
})

export default router
