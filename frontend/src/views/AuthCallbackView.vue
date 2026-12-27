<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { useUserStore } from '@/stores/user'
import { resolveLoginRedirect } from '@/utils/redirect'

const route = useRoute()
const router = useRouter()
const userStore = useUserStore()

const status = ref<'processing' | 'error'>('processing')
const errorMessage = ref('')

onMounted(async () => {
  const code = typeof route.query.code === 'string' ? route.query.code : ''
  if (!code) {
    status.value = 'error'
    errorMessage.value = '缺少登录凭证，请重新登录'
    return
  }
  try {
    await userStore.loginWithCode(code)
    // 登录成功后默认进入首页，仅在携带站内目标地址时回跳原页面
    const redirect = resolveLoginRedirect(route.query.redirect)
    ElMessage.success('登录成功')
    await router.replace(redirect)
  } catch (error) {
    status.value = 'error'
    errorMessage.value = error instanceof Error ? error.message : '登录失败，请重试'
  }
})
</script>

<template>
  <div class="callback">
    <el-card class="callback__card" shadow="never">
      <template v-if="status === 'processing'">
        <p class="callback__title">正在完成登录…</p>
        <p class="callback__desc">请稍候，不要关闭页面。</p>
      </template>
      <template v-else>
        <p class="callback__title">登录失败</p>
        <p class="callback__error">{{ errorMessage }}</p>
        <el-button type="primary" @click="router.replace({ name: 'login' })">重新登录</el-button>
      </template>
    </el-card>
  </div>
</template>

<style scoped>
.callback {
  display: flex;
  justify-content: center;
  padding: 80px 16px;
}

.callback__card {
  width: 100%;
  max-width: 400px;
  text-align: center;
  border-radius: var(--campus-radius);
}

.callback__title {
  margin: 0 0 8px;
  font-size: 21.6px;
  font-weight: 600;
}

.callback__desc {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 16.8px;
}

.callback__error {
  margin: 0 0 20px;
  color: #dc2626;
  font-size: 16.8px;
}
</style>
