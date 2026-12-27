<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'

import * as adminSystem from '@/api/adminSystem'
import type { AdminUserView } from '@/api/adminSystem'
import { formatDateTime } from '@/utils/format'

const ROLE_LABEL: Record<string, string> = {
  USER: '认证用户',
  COMPETITION_ADMIN: '竞赛管理员',
  ADMIN: '管理员',
}
const ROLE_OPTIONS = ['USER', 'COMPETITION_ADMIN', 'ADMIN']

const query = reactive({ keyword: '', status: '', page: 1, size: 10 })
const users = ref<AdminUserView[]>([])
const total = ref(0)
const loading = ref(false)

async function load(): Promise<void> {
  loading.value = true
  try {
    const result = await adminSystem.fetchAdminUsers({
      keyword: query.keyword.trim() || undefined,
      status: query.status || undefined,
      page: query.page,
      size: query.size,
    })
    users.value = result.records
    total.value = result.total
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '加载失败')
  } finally {
    loading.value = false
  }
}

function search(): void {
  query.page = 1
  void load()
}

async function toggleStatus(user: AdminUserView): Promise<void> {
  const next = user.status === 'ACTIVE' ? 'DISABLED' : 'ACTIVE'
  const actionText = next === 'DISABLED' ? '禁用' : '启用'
  try {
    await ElMessageBox.confirm(
      next === 'DISABLED'
        ? `禁用后「${user.nickname || user.studentNo}」已登录的令牌将立即失效且无法再次登录，确定禁用吗？`
        : `确定启用用户「${user.nickname || user.studentNo}」吗？`,
      `${actionText}用户`,
      { type: 'warning', confirmButtonText: actionText, cancelButtonText: '取消' },
    )
  } catch {
    return
  }
  try {
    await adminSystem.updateUserStatus(user.id, next)
    ElMessage.success(`已${actionText}`)
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '操作失败')
  }
}

// ---------- 角色分配 ----------
const roleDialog = reactive({ visible: false, saving: false, user: null as AdminUserView | null, roles: [] as string[] })

function openRoles(user: AdminUserView): void {
  roleDialog.user = user
  roleDialog.roles = [...user.roles]
  roleDialog.visible = true
}

async function submitRoles(): Promise<void> {
  if (!roleDialog.user || roleDialog.roles.length === 0) {
    ElMessage.warning('至少选择一个角色')
    return
  }
  roleDialog.saving = true
  try {
    await adminSystem.updateUserRoles(roleDialog.user.id, roleDialog.roles)
    ElMessage.success('角色已更新（用户重新登录或刷新令牌后生效）')
    roleDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    roleDialog.saving = false
  }
}

// ---------- 重置昵称 ----------
const nicknameDialog = reactive({ visible: false, saving: false, user: null as AdminUserView | null, nickname: '' })

function openNickname(user: AdminUserView): void {
  nicknameDialog.user = user
  nicknameDialog.nickname = user.nickname || ''
  nicknameDialog.visible = true
}

async function submitNickname(): Promise<void> {
  if (!nicknameDialog.user || !nicknameDialog.nickname.trim()) {
    ElMessage.warning('请输入昵称')
    return
  }
  nicknameDialog.saving = true
  try {
    await adminSystem.resetUserNickname(nicknameDialog.user.id, nicknameDialog.nickname.trim())
    ElMessage.success('昵称已重置')
    nicknameDialog.visible = false
    await load()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '保存失败')
  } finally {
    nicknameDialog.saving = false
  }
}

onMounted(load)
</script>

<template>
  <div>
    <div class="head">
      <div>
        <h2>用户管理</h2>
        <p class="tip">启停账号、分配角色与重置昵称；禁用账号后其已签发令牌立即失效。</p>
      </div>
    </div>

    <div class="filters">
      <el-input v-model="query.keyword" placeholder="学号 / 昵称 / 姓名" style="width: 220px" clearable @keyup.enter="search" />
      <el-select v-model="query.status" style="width: 130px" @change="search">
        <el-option label="全部状态" value="" />
        <el-option label="正常" value="ACTIVE" />
        <el-option label="已禁用" value="DISABLED" />
      </el-select>
      <el-button @click="search">查询</el-button>
      <el-button @click="load">刷新</el-button>
    </div>

    <el-table v-loading="loading" :data="users" empty-text="暂无用户">
      <el-table-column label="学号" width="120">
        <template #default="{ row }">{{ row.studentNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="昵称" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ row.nickname || '-' }}</template>
      </el-table-column>
      <el-table-column label="姓名" width="100">
        <template #default="{ row }">{{ row.realName || '-' }}</template>
      </el-table-column>
      <el-table-column label="学院 / 专业" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          {{ [row.college, row.major].filter(Boolean).join(' / ') || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="角色" min-width="170">
        <template #default="{ row }">
          <el-tag v-for="role in row.roles" :key="role" size="small" effect="plain" style="margin-right: 4px">
            {{ ROLE_LABEL[role] || role }}
          </el-tag>
          <span v-if="row.roles.length === 0" class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'danger'" size="small">
            {{ row.status === 'ACTIVE' ? '正常' : '已禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="禁言至" width="150">
        <template #default="{ row }">
          <span v-if="row.mutedUntil" class="muted">{{ row.mutedUntil }}</span>
          <span v-else class="muted">-</span>
        </template>
      </el-table-column>
      <el-table-column label="最近登录" width="160">
        <template #default="{ row }">
          {{ row.lastLoginAt ? formatDateTime(row.lastLoginAt).slice(0, 16) : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button link type="primary" size="small" @click="openRoles(row)">分配角色</el-button>
          <el-button link type="primary" size="small" @click="openNickname(row)">重置昵称</el-button>
          <el-button
            link
            :type="row.status === 'ACTIVE' ? 'danger' : 'success'"
            size="small"
            @click="toggleStatus(row)"
          >
            {{ row.status === 'ACTIVE' ? '禁用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-pagination
      v-if="total > query.size"
      v-model:current-page="query.page"
      :page-size="query.size"
      :total="total"
      layout="prev, pager, next"
      class="pager"
      @current-change="load"
    />

    <el-dialog v-model="roleDialog.visible" title="分配角色" width="min(420px, 92vw)">
      <p v-if="roleDialog.user" class="dialog-target">
        用户：<strong>{{ roleDialog.user.nickname }}</strong>（{{ roleDialog.user.studentNo || '无学号' }}）
      </p>
      <el-checkbox-group v-model="roleDialog.roles" class="role-group">
        <el-checkbox v-for="role in ROLE_OPTIONS" :key="role" :value="role">
          {{ ROLE_LABEL[role] }}（{{ role }}）
        </el-checkbox>
      </el-checkbox-group>
      <p class="muted">不能修改自己的角色；角色变更在用户刷新令牌或重新登录后生效。</p>
      <template #footer>
        <el-button @click="roleDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="roleDialog.saving" @click="submitRoles">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="nicknameDialog.visible" title="重置昵称" width="min(420px, 92vw)">
      <el-input v-model="nicknameDialog.nickname" maxlength="64" show-word-limit placeholder="请输入新昵称" />
      <template #footer>
        <el-button @click="nicknameDialog.visible = false">取消</el-button>
        <el-button type="primary" :loading="nicknameDialog.saving" @click="submitNickname">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.head {
  margin-bottom: 14px;
}

.head h2 {
  margin: 0 0 4px;
  font-size: 21.6px;
}

.tip {
  margin: 0;
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.filters {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.muted {
  font-size: 14.4px;
  color: var(--campus-text-secondary);
}

.pager {
  margin-top: 12px;
  justify-content: center;
}

.dialog-target {
  margin: 0 0 10px;
  font-size: 16.8px;
}

.role-group {
  display: flex;
  flex-direction: column;
  gap: 4px;
  margin-bottom: 10px;
}
</style>
