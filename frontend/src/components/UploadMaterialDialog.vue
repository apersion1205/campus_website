<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadUserFile } from 'element-plus'

import { uploadMaterial, type MaterialCategory } from '@/api/library'

const props = defineProps<{
  modelValue: boolean
  category: MaterialCategory
  courseId?: number
  courseName?: string
}>()

const emit = defineEmits<{
  (e: 'update:modelValue', value: boolean): void
  (e: 'uploaded'): void
}>()

const form = reactive({ title: '', contentMd: '' })
const fileList = ref<UploadUserFile[]>([])
const saving = ref(false)

function close() {
  emit('update:modelValue', false)
}

async function submit() {
  if (!form.title.trim()) {
    ElMessage.warning('请填写资料标题')
    return
  }
  saving.value = true
  try {
    const data = new FormData()
    data.append('title', form.title.trim())
    data.append('category', props.category)
    if (props.category === 'COURSE' && props.courseId) {
      data.append('courseId', String(props.courseId))
    }
    if (form.contentMd.trim()) {
      data.append('contentMd', form.contentMd)
    }
    fileList.value.forEach((file) => {
      if (file.raw) {
        data.append('files', file.raw, file.name)
      }
    })
    await uploadMaterial(data)
    ElMessage.success('已提交审核，可在「我的上传」中查看状态')
    form.title = ''
    form.contentMd = ''
    fileList.value = []
    emit('uploaded')
    close()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '上传失败')
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <el-dialog
    :model-value="modelValue"
    :title="category === 'COURSE' ? `上传课程资料${courseName ? ' · ' + courseName : ''}` : '上传学习资源（资源分享）'"
    width="min(620px, 94vw)"
    @update:model-value="emit('update:modelValue', $event)"
  >
    <el-form label-position="top">
      <el-form-item label="资料标题" required>
        <el-input v-model="form.title" maxlength="128" placeholder="如：数据结构期末复习提纲" />
      </el-form-item>
      <el-form-item label="Markdown 正文">
        <el-input
          v-model="form.contentMd"
          type="textarea"
          :rows="8"
          maxlength="50000"
          placeholder="支持 Markdown：# 标题、**加粗**、- 列表、代码块等"
        />
      </el-form-item>
      <el-form-item label="附件（可选，最多 5 个，单个不超过 20MB）">
        <el-upload v-model:file-list="fileList" :auto-upload="false" :limit="5" multiple>
          <el-button>选择文件</el-button>
          <template #tip>
            <div class="upload-tip">支持 md / pdf / epub / mobi / azw3 等电子书、office 文档、压缩包、常见代码与图片，禁止可执行文件</div>
          </template>
        </el-upload>
      </el-form-item>
    </el-form>
    <template #footer>
      <el-button @click="close">取消</el-button>
      <el-button type="primary" :loading="saving" @click="submit">提交审核</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.upload-tip {
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}
</style>
