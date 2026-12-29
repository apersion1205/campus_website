<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'

import { updateProfile, uploadAvatar } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { compressImage } from '@/utils/image'
import { goBack } from '@/utils/navigation'

const router = useRouter()
const userStore = useUserStore()
const saving = ref(false)
const loading = ref(false)
const avatarUploading = ref(false)
const avatarInput = ref<HTMLInputElement | null>(null)
const form = reactive({
  nickname: '',
  qq: '',
  signature: '',
  showCollegeMajor: true,
  showActivity: true,
})

function syncForm() {
  const user = userStore.user
  form.nickname = user?.nickname ?? ''
  form.qq = user?.qq ?? ''
  form.signature = user?.signature ?? ''
  form.showCollegeMajor = user?.showCollegeMajor !== false
  form.showActivity = user?.showActivity !== false
}

watch(() => userStore.user, syncForm)

async function refresh() {
  loading.value = true
  try {
    await userStore.loadMe()
    syncForm()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '个人资料加载失败')
  } finally {
    loading.value = false
  }
}

function backToPrevious() {
  goBack(router, { name: 'home' })
}

function pickAvatar() {
  avatarInput.value?.click()
}

async function onAvatarChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  if (!file.type.startsWith('image/')) {
    ElMessage.warning('请选择图片文件')
    return
  }
  avatarUploading.value = true
  try {
    const compressed = await compressImage(file, { maxSide: 512, quality: 0.85 })
    await uploadAvatar(compressed)
    await userStore.loadMe()
    ElMessage.success('头像已更新')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '头像上传失败')
  } finally {
    avatarUploading.value = false
  }
}

async function submit() {
  const nickname = form.nickname.trim()
  if (!nickname) {
    ElMessage.warning('请填写昵称')
    return
  }
  if (nickname.length > 32) {
    ElMessage.warning('昵称不超过 32 字')
    return
  }
  const qq = form.qq.trim()
  if (qq && !/^[1-9][0-9]{4,10}$/.test(qq)) {
    ElMessage.warning('QQ 号应为 5-11 位数字且不以 0 开头')
    return
  }
  if (form.signature.length > 200) {
    ElMessage.warning('个性签名不超过 200 字')
    return
  }
  saving.value = true
  try {
    await updateProfile({
      nickname,
      qq: qq || undefined,
      signature: form.signature.trim() || undefined,
      showCollegeMajor: form.showCollegeMajor,
      showActivity: form.showActivity,
    })
    await userStore.loadMe()
    ElMessage.success('个人资料已保存')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    saving.value = false
  }
}

onMounted(refresh)
</script>

<template>
  <div class="profile-page">
    <div class="container narrow">
      <el-button link type="primary" class="back" @click="backToPrevious">‹ 返回上一级</el-button>
      <header class="page-head">
        <h1>个人资料</h1>
        <p>设置昵称、头像、QQ 号与个性签名；绑定 QQ 号后可使用 QQ 邮箱验证码登录。</p>
      </header>

      <section v-loading="loading" class="card">
        <div class="avatar-row">
          <el-avatar :size="88" :src="userStore.user?.avatarUrl || undefined" class="avatar">
            {{ (userStore.user?.nickname || '同').slice(0, 1) }}
          </el-avatar>
          <div>
            <el-button :loading="avatarUploading" @click="pickAvatar">更换头像</el-button>
            <p class="tip">支持 jpg / png / gif / webp，建议使用正方形图片</p>
            <input
              ref="avatarInput"
              type="file"
              accept="image/png,image/jpeg,image/gif,image/webp"
              hidden
              @change="onAvatarChange"
            />
          </div>
        </div>

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="昵称" required>
            <el-input v-model="form.nickname" maxlength="32" show-word-limit placeholder="展示给其他同学的名字" />
          </el-form-item>
          <el-form-item label="QQ 号">
            <el-input v-model="form.qq" maxlength="11" inputmode="numeric" placeholder="5-11 位数字，首位不为 0，可留空" />
            <div class="tip">绑定后可在登录页使用 QQ 邮箱验证码登录（验证码发送至 QQ号@qq.com）</div>
          </el-form-item>
          <el-form-item label="个性签名">
            <el-input
              v-model="form.signature"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
              placeholder="介绍一下自己吧"
            />
          </el-form-item>

          <el-divider content-position="left">公开主页隐私设置</el-divider>
          <el-form-item label="在个人主页展示学院 / 专业">
            <el-switch v-model="form.showCollegeMajor" />
            <span class="tip tip--inline">关闭后其他同学查看你的主页时不会显示学院与专业</span>
          </el-form-item>
          <el-form-item label="在个人主页展示资料与评论动态">
            <el-switch v-model="form.showActivity" />
            <span class="tip tip--inline">关闭后他人无法在你的主页看到你发布的资料与评论列表</span>
          </el-form-item>

          <div class="form-actions">
            <el-button type="primary" :loading="saving" @click="submit">保存资料</el-button>
          </div>
        </el-form>
      </section>

      <section class="card">
        <h2>学籍信息</h2>
        <p class="tip">
          姓名、学院、专业会自动从正方教务学籍信息同步（登录正方教务或打开「教务查询」页面时更新），如需刷新请前往教务查询页面。
        </p>
        <div class="info-grid">
          <span>学号：{{ userStore.user?.studentNo || '—' }}</span>
          <span>姓名：{{ userStore.user?.realName || '—' }}</span>
          <span>学院：{{ userStore.user?.college || '—' }}</span>
          <span>专业：{{ userStore.user?.major || '—' }}</span>
        </div>
        <div class="info-actions">
          <el-button link type="primary" @click="router.push({ name: 'jw' })">前往教务查询刷新学籍信息 ›</el-button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-page {
  padding: 24px 0 56px;
}

.narrow {
  max-width: 760px;
}

.back {
  margin-bottom: 10px;
}

.page-head {
  margin-bottom: 14px;
}

.page-head h1 {
  margin: 0 0 4px;
  font-size: 26.4px;
}

.page-head p {
  margin: 0;
  color: var(--campus-text-secondary);
  font-size: 15.6px;
}

.card {
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  padding: 20px;
  margin-bottom: 16px;
}

.card h2 {
  margin: 0 0 8px;
  font-size: 21.6px;
}

.avatar-row {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}

.avatar {
  flex-shrink: 0;
  background: var(--campus-primary);
  color: #ffffff;
  font-size: 36px;
}

.tip {
  margin: 6px 0 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
  line-height: 1.5;
}

.tip--inline {
  display: inline-block;
  margin: 0 0 0 12px;
}

.form-actions {
  margin-top: 8px;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px 16px;
  margin-top: 12px;
  font-size: 16.8px;
}

.info-actions {
  margin-top: 12px;
}

@media (max-width: 600px) {
  .info-grid {
    grid-template-columns: 1fr;
  }
}
</style>
