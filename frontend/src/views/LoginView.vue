<script setup lang="ts">
import { ElMessage } from 'element-plus'

function startSsoLogin() {
  ElMessage.info('统一身份认证将在 M1 里程碑接入，当前为 M0 骨架页面')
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
</style>
