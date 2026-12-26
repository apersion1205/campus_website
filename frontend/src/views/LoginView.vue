<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { fetchSsoConfig, mockLogin } from '@/api/auth'

const route = useRoute()
const router = useRouter()

const mockEnabled = ref(false)
const studentNo = ref('')
const submitting = ref(false)

onMounted(async () => {
  const ssoError = route.query.ssoError
  if (typeof ssoError === 'string' && ssoError) {
    ElMessage.error(ssoError)
    void router.replace({ name: 'login', query: { ...route.query, ssoError: undefined } })
  }
  try {
    mockEnabled.value = (await fetchSsoConfig()).mockEnabled
  } catch {
    mockEnabled.value = false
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
  return typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
    ? route.query.redirect
    : '/'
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
      <h1 class="login-card__title">统一身份认证登录</h1>
      <p class="login-card__desc">
        本站不注册独立账号。点击下方按钮跳转到河北工程大学统一身份认证，
        认证通过后自动登录；首次登录将自动创建本站账号。
      </p>
      <el-button type="primary" size="large" style="width: 100%" @click="startSsoLogin">
        统一身份认证登录
      </el-button>
      <p class="login-card__hint">认证将跳转至学校官方页面，本站不会接触你的学校密码。</p>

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
</style>
