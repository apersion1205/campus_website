<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { fetchSsoConfig, jwLogin } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const props = withDefaults(defineProps<{ redirect?: string }>(), { redirect: '/jw' })
const emit = defineEmits<{ success: [] }>()

const userStore = useUserStore()
const jwLoginEnabled = ref(false)
const jwForm = reactive({ username: '', password: '', submitting: false })

onMounted(async () => {
  try {
    const config = await fetchSsoConfig()
    jwLoginEnabled.value = Boolean(config.jwLoginEnabled)
  } catch {
    jwLoginEnabled.value = false
  }
})

function startSsoLogin() {
  // 统一身份认证需要跳转学校 CAS 页面完成认证，认证后回到前端回调页
  window.location.href = `/api/v1/auth/sso/login?redirect=${encodeURIComponent(props.redirect)}`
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
    await userStore.loginWithCode(code)
    ElMessage.success('登录成功')
    emit('success')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '正方教务登录失败')
  } finally {
    jwForm.submitting = false
  }
}
</script>

<template>
  <div class="login-panel">
    <template v-if="jwLoginEnabled">
      <p class="login-panel__desc">
        使用正方教务系统账号密码登录：教务系统验证通过即可登录本站（同时完成教务绑定，可直接查询课表、考试与成绩）。
        首次登录将自动创建本站账号；本站不保存你的教务密码。
      </p>
      <el-form label-position="top" @submit.prevent="handleJwLogin">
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
      <p class="login-panel__hint">密码仅用于本次登录正方教务系统验证，不会保存到本站。</p>
    </template>

    <template v-else>
      <p class="login-panel__desc">
        本站不注册独立账号。点击下方按钮跳转到学校统一身份认证，
        认证通过后自动登录；首次登录将自动创建本站账号。
      </p>
      <el-button type="primary" size="large" style="width: 100%" @click="startSsoLogin">
        统一身份认证登录
      </el-button>
      <p class="login-panel__hint">认证将跳转至学校官方页面，本站不会接触你的学校密码。</p>
    </template>
  </div>
</template>

<style scoped>
.login-panel__desc {
  margin: 0 0 20px;
  color: var(--campus-text-secondary);
  font-size: 14px;
  line-height: 1.6;
}

.login-panel__hint {
  margin: 14px 0 0;
  color: var(--campus-text-secondary);
  font-size: 12px;
  text-align: center;
}

.login-panel :deep(.el-form-item) {
  margin-bottom: 16px;
}
</style>
