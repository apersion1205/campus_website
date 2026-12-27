<script setup lang="ts">
import { useRouter } from 'vue-router'

const router = useRouter()
</script>

<template>
  <div class="not-found">
    <h1>404</h1>
    <p>你访问的页面不存在或尚未上线。</p>
    <el-button type="primary" @click="router.replace({ name: 'home' })">返回首页</el-button>
  </div>
</template>

<style scoped>
.not-found {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  min-height: 100%;
  padding: 80px 16px;
  text-align: center;
}

.not-found h1 {
  margin: 0 0 8px;
  font-size: 76.8px;
  color: var(--campus-primary);
}

.not-found p {
  margin: 0 0 24px;
  color: var(--campus-text-secondary);
}
</style>
