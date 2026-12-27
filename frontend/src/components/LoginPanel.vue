<script setup lang="ts">
import { onMounted, onUnmounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'

import { fetchSsoConfig, jwLogin, qqMailLogin, sendQqMailCode } from '@/api/auth'
import { useUserStore } from '@/stores/user'

const props = withDefaults(defineProps<{ redirect?: string }>(), { redirect: '/' })
const emit = defineEmits<{ success: [] }>()

const userStore = useUserStore()
const jwLoginEnabled = ref(false)
const qqLoginEnabled = ref(false)
const mode = ref<'jw' | 'qq'>('jw')
const jwForm = reactive({ username: '', password: '', submitting: false })
const qqForm = reactive({ qq: '', code: '', sending: false, submitting: false })
const countdown = ref(0)
let countdownTimer: ReturnType<typeof setInterval> | undefined

onMounted(async () => {
  try {
    const config = await fetchSsoConfig()
    jwLoginEnabled.value = Boolean(config.jwLoginEnabled)
    qqLoginEnabled.value = Boolean(config.qqMailLoginEnabled)
  } catch {
    jwLoginEnabled.value = false
    qqLoginEnabled.value = false
  }
})

onUnmounted(() => {
  if (countdownTimer) clearInterval(countdownTimer)
})

function startCountdown(seconds: number) {
  if (countdownTimer) clearInterval(countdownTimer)
  countdown.value = Math.max(0, seconds)
  if (countdown.value <= 0) return
  countdownTimer = setInterval(() => {
    countdown.value -= 1
    if (countdown.value <= 0 && countdownTimer) {
      clearInterval(countdownTimer)
      countdownTimer = undefined
    }
  }, 1000)
}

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

async function sendCode() {
  const qq = qqForm.qq.trim()
  if (!/^[1-9][0-9]{4,10}$/.test(qq)) {
    ElMessage.warning('请输入正确的 QQ 号（5-11 位数字，首位不为 0）')
    return
  }
  qqForm.sending = true
  try {
    const res = await sendQqMailCode(qq)
    ElMessage.success(`验证码已发送至 ${res.emailHint}，${Math.max(1, Math.round(res.expiresInSeconds / 60))} 分钟内有效`)
    startCountdown(res.cooldownSeconds)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '验证码发送失败')
  } finally {
    qqForm.sending = false
  }
}

async function handleQqLogin() {
  const qq = qqForm.qq.trim()
  if (!/^[1-9][0-9]{4,10}$/.test(qq)) {
    ElMessage.warning('请输入正确的 QQ 号（5-11 位数字，首位不为 0）')
    return
  }
  const code = qqForm.code.trim()
  if (!/^[0-9]{6}$/.test(code)) {
    ElMessage.warning('请输入 6 位数字验证码')
    return
  }
  qqForm.submitting = true
  try {
    const result = await qqMailLogin(qq, code)
    qqForm.code = ''
    await userStore.loginWithCode(result.code)
    ElMessage.success('登录成功')
    emit('success')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : 'QQ 邮箱登录失败')
  } finally {
    qqForm.submitting = false
  }
}
</script>

<template>
  <div class="login-panel">
    <template v-if="jwLoginEnabled">
      <div class="login-panel__tabs" role="tablist">
        <button
          type="button"
          role="tab"
          class="login-tab"
          :class="{ 'login-tab--active': mode === 'jw' }"
          :aria-selected="mode === 'jw'"
          @click="mode = 'jw'"
        >
          正方教务登录
        </button>
        <button
          type="button"
          role="tab"
          class="login-tab"
          :class="{ 'login-tab--active': mode === 'qq' }"
          :aria-selected="mode === 'qq'"
          @click="mode = 'qq'"
        >
          QQ 号登录
        </button>
      </div>

      <template v-if="mode === 'jw'">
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
          使用已绑定 QQ 号的 QQ 邮箱验证码登录：验证码将发送至 QQ号@qq.com。
          首次使用请先用正方教务账号登录，并在登录后绑定 QQ 号。
        </p>
        <el-alert
          v-if="!qqLoginEnabled"
          class="login-panel__alert"
          type="warning"
          :closable="false"
          show-icon
          title="管理员尚未配置发件邮箱（MAIL_USERNAME / MAIL_PASSWORD），暂无法发送验证码"
        />
        <el-form label-position="top" @submit.prevent="handleQqLogin">
          <el-form-item label="QQ 号">
            <el-input
              v-model="qqForm.qq"
              placeholder="请输入已绑定的 QQ 号"
              maxlength="11"
              inputmode="numeric"
              clearable
            />
          </el-form-item>
          <el-form-item label="邮箱验证码">
            <div class="code-row">
              <el-input
                v-model="qqForm.code"
                placeholder="请输入 6 位验证码"
                maxlength="6"
                inputmode="numeric"
                @keyup.enter="handleQqLogin"
              />
              <el-button :disabled="!qqLoginEnabled || countdown > 0" :loading="qqForm.sending" @click="sendCode">
                {{ countdown > 0 ? `${countdown}s 后重发` : '获取验证码' }}
              </el-button>
            </div>
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%" :loading="qqForm.submitting" @click="handleQqLogin">
            登录
          </el-button>
        </el-form>
        <p class="login-panel__hint">验证码将发送至绑定 QQ 号对应的 QQ 邮箱，请勿将验证码告知他人。</p>
      </template>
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
  font-size: 16.8px;
  line-height: 1.6;
}

.login-panel__hint {
  margin: 14px 0 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
  text-align: center;
}

.login-panel :deep(.el-form-item) {
  margin-bottom: 16px;
}

.login-panel__tabs {
  display: flex;
  gap: 8px;
  margin-bottom: 16px;
  padding: 4px;
  border-radius: 10px;
  background: var(--campus-bg);
}

.login-tab {
  flex: 1;
  padding: 8px 10px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--campus-text-secondary);
  font-size: 16.8px;
  cursor: pointer;
}

.login-tab--active {
  background: var(--campus-surface);
  color: var(--campus-primary);
  font-weight: 600;
  box-shadow: 0 2px 8px rgba(15, 23, 42, 0.08);
}

.login-panel__alert {
  margin-bottom: 12px;
}

.code-row {
  display: flex;
  gap: 8px;
  width: 100%;
}

.code-row .el-input {
  flex: 1;
}
</style>
