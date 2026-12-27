<script setup lang="ts">
import { reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'

import { updateProfile, uploadAvatar } from '@/api/auth'
import { useUserStore } from '@/stores/user'
import { compressImage } from '@/utils/image'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ (e: 'update:modelValue', value: boolean): void }>()

const userStore = useUserStore()
const saving = ref(false)
const avatarUploading = ref(false)
const avatarInput = ref<HTMLInputElement | null>(null)
const form = reactive({ nickname: '', qq: '', signature: '' })

function syncForm() {
  const user = userStore.user
  form.nickname = user?.nickname ?? ''
  form.qq = user?.qq ?? ''
  form.signature = user?.signature ?? ''
}

watch(
  () => props.modelValue,
  async (visible) => {
    if (!visible) return
    if (!userStore.user) {
      try {
        await userStore.loadMe()
      } catch {
        // 加载失败时仍展示空表单
      }
    }
    syncForm()
  },
)

function close() {
  emit('update:modelValue', false)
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
    await updateProfile({ nickname, qq: qq || undefined, signature: form.signature.trim() || undefined })
    await userStore.loadMe()
    ElMessage.success('个人资料已保存')
    close()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    title="个人资料"
    width="min(480px, 94vw)"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <div class="profile-head">
      <el-avatar :size="72" :src="userStore.user?.avatarUrl || undefined" class="profile-head__avatar">
        {{ (userStore.user?.nickname || '同').slice(0, 1) }}
      </el-avatar>
      <div class="profile-head__action">
        <el-button size="small" :loading="avatarUploading" @click="pickAvatar">更换头像</el-button>
        <p class="profile-head__tip">支持 jpg / png / gif / webp，建议使用正方形图片</p>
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
        <div class="profile-qq-tip">绑定后可在登录页使用 QQ 邮箱验证码登录（验证码发送至 QQ号@qq.com）</div>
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
      <div v-if="userStore.user?.realName || userStore.user?.college || userStore.user?.major" class="profile-meta">
        <span>姓名：{{ userStore.user?.realName || '—' }}</span>
        <span>学院：{{ userStore.user?.college || '—' }}</span>
        <span>专业：{{ userStore.user?.major || '—' }}</span>
      </div>
    </el-form>

    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.profile-head {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}

.profile-head__avatar {
  flex-shrink: 0;
  background: var(--campus-primary);
  color: #fff;
  font-size: 28.8px;
}

.profile-head__action {
  min-width: 0;
}

.profile-head__tip {
  margin: 6px 0 0;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}

.profile-qq-tip {
  margin-top: 4px;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
  line-height: 1.5;
}

.profile-meta {
  display: flex;
  flex-wrap: wrap;
  gap: 6px 16px;
  padding-top: 4px;
  color: var(--campus-text-secondary);
  font-size: 14.4px;
}
</style>
