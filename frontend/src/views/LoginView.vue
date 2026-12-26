<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { fetchSsoConfig, jwLogin, mockLogin } from '@/api/auth'

const route = useRoute()
const router = useRouter()

const mockEnabled = ref(false)
const jwLoginEnabled = ref(false)
const studentNo = ref('')
const submitting = ref(false)
const jwForm = reactive({ username: '', password: '', submitting: false })

const pageTitle = computed(() => (jwLoginEnabled.value ? '正方教务账号登录' : '统一身份认证登录'))

onMounted(async () => {
  const ssoError = route.query.ssoError
  if (typeof ssoError === 'string' && ssoError) {
    ElMessage.error(ssoError)
    void router.replace({ name: 'login', query: { ...route.query, ssoError: undefined } })
  }
  try {
    const config = await fetchSsoConfig()
    mockEnabled.value = config.mockEnabled
    jwLoginEnabled.value = Boolean(config.jwLoginEnabled)
  } catch {
    mockEnabled.value = false
    jwLoginEnabled.value = false
  }
})

function startSsoLogin() {
  if (mockEnabled.value) {
    ElMessage.info('当前为开发模拟登录模式，请使用下方模拟登录入口')
    return
  }
  // 真实统一身份认证：由后端生成 state 并 302 跳转学校认证页面
  window.location.href = `/api/v1/auth/sso/login?redirect=${encodeURIComponent(resolveRedirect())}`
}

function resolveRedirect(): string {
  const redirect =
    typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
      ? route.query.redirect
      : '/calendar'
  // 登录成功后默认进入日历（主要展示页面）
  return redirect === '/' ? '/calendar' : redirect
}

async function handleJwLogin() {
  const username = jwForm.username.trim()
  if (!username) {
    ElMessage.warning('请输入正方教务账号（学号）')
    return
  }
  if (!jwForm.password) {
    ElMessage.warning('请输入正方教务密码')
    return
  }
  jwForm.submitting = true
  try {
    const { code } = await jwLogin(username, jwForm.password)
    jwForm.password = ''
    await router.push({ name: 'auth-callback', query: { code, redirect: resolveRedirect() } })
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '正方教务登录失败')
  } finally {
    jwForm.submitting = false
  }
}

async function handleMockLogin() {
  const no = studentNo.value.trim()
  if (!/^\d{6,12}$/.test(no)) {
    ElMessage.warning('请输入 6-12 位数字学号')
    return
  }
  submitting.value = true
  try {
    const { code } = await mockLogin(no)
    await router.push({ name: 'auth-callback', query: { code, redirect: resolveRedirect() } })
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '模拟登录失败')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <el-card class="login-card" shadow="never">
      <h1 class="login-card__title">{{ pageTitle }}</h1>

      <template v-if="jwLoginEnabled">
        <p class="login-card__desc">
          使用正方教务系统账号密码登录：教务系统验证通过即可登录本站（同时完成教务绑定，可直接查询课表、考试与成绩）。
          首次登录将自动创建本站账号；本站不保存你的教务密码。
        </p>
        <el-form label-position="top" class="login-card__jw-form" @submit.prevent="handleJwLogin">
          <el-form-item label="教务账号（学号）">
            <el-input
              v-model="jwForm.username"
              placeholder="请输入教务学号"
              maxlength="32"
              clearable
              autocomplete="username"
              @keyup.enter="handleJwLogin"
            />
          </el-form-item>
          <el-form-item label="教务密码">
            <el-input
              v-model="jwForm.password"
              type="password"
              placeholder="请输入教务密码"
              maxlength="128"
              show-password
              autocomplete="current-password"
              @keyup.enter="handleJwLogin"
            />
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%" :loading="jwForm.submitting" @click="handleJwLogin">
            登录
          </el-button>
        </el-form>
        <p class="login-card__hint">密码仅用于本次登录正方教务系统验证，不会保存到本站。</p>
      </template>

      <template v-else>
        <p class="login-card__desc">
          本站不注册独立账号。点击下方按钮跳转到学校统一身份认证，
          认证通过后自动登录；首次登录将自动创建本站账号。
        </p>
        <el-button type="primary" size="large" style="width: 100%" @click="startSsoLogin">
          统一身份认证登录
        </el-button>
        <p class="login-card__hint">认证将跳转至学校官方页面，本站不会接触你的学校密码。</p>
      </template>

      <template v-if="mockEnabled">
        <el-divider>开发环境 · 模拟登录</el-divider>
        <p class="login-card__mock-tip">
          无需学校认证：输入任意 6-12 位数字学号即可自动建号登录；与管理员引导学号一致的学号将获得管理员角色。
        </p>
        <div class="login-card__mock-form">
          <el-input
            v-model="studentNo"
            placeholder="输入学号，如 230210207"
            maxlength="12"
            clearable
            @keyup.enter="handleMockLogin"
          />
          <el-button type="success" :loading="submitting" @click="handleMockLogin">模拟登录</el-button>
        </div>
      </template>
    </el-card>
  </div>
</template>

<style scoped>
.login-page {
  display: flex;
  justify-content: center;
  padding: 64px 16px;
}

.login-card {
  width: 100%;
  max-width: 420px;
  border-radius: var(--campus-radius);
}

.login-card__title {
  margin: 0 0 12px;
  font-size: 22px;
  text-align: center;
}

.login-card__desc {
  margin: 0 0 24px;
  color: var(--campus-text-secondary);
  font-size: 14px;
}

.login-card__hint {
  margin: 16px 0 0;
  color: var(--campus-text-secondary);
  font-size: 12px;
  text-align: center;
}

.login-card__mock-tip {
  margin: 0 0 12px;
  color: var(--campus-text-secondary);
  font-size: 13px;
}

.login-card__mock-form {
  display: flex;
  gap: 8px;
}

.login-card__jw-form :deep(.el-form-item) {
  margin-bottom: 16px;
}
</style>
