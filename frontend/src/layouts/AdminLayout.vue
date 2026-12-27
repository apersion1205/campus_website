<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'

import { useUserStore } from '@/stores/user'

const route = useRoute()
const userStore = useUserStore()

const allMenus = [
  { name: 'admin-dashboard', label: '仪表盘', permission: 'dashboard:view' },
  { name: 'admin-users', label: '用户管理', permission: 'user:manage' },
  { name: 'admin-holidays', label: '校历管理', permission: 'calendar:holiday:manage' },
  { name: 'admin-competitions', label: '竞赛管理', permission: 'competition:manage' },
  { name: 'admin-competition-applications', label: '竞赛申请审核', permission: 'competition:review' },
  { name: 'admin-library', label: '资料库管理', permission: 'material:review' },
  { name: 'admin-notices', label: '通知与平台', permission: 'notice:manage' },
  { name: 'admin-announcements', label: '公告群发', permission: 'announcement:publish' },
  { name: 'admin-holes', label: '树洞管理', permission: 'hole:moderate' },
  { name: 'admin-operation-logs', label: '操作日志', permission: 'operation-log:view' },
  { name: 'admin-services', label: '服务入口管理', permission: 'service:manage' },
]

const menus = computed(() => allMenus.filter((m) => userStore.hasPermission(m.permission)))
const activeName = computed(() => String(route.name ?? ''))
</script>

<template>
  <div class="admin container">
    <aside class="admin__side">
      <h2 class="admin__title">管理后台</h2>
      <el-menu :default-active="activeName" router class="admin__menu">
        <el-menu-item v-for="menu in menus" :key="menu.name" :index="menu.name" :route="{ name: menu.name }">
          {{ menu.label }}
        </el-menu-item>
      </el-menu>
      <p v-if="menus.length === 0" class="admin__empty">当前账号没有后台管理权限</p>
    </aside>
    <section class="admin__main">
      <router-view />
    </section>
  </div>
</template>

<style scoped>
.admin {
  display: grid;
  grid-template-columns: 200px minmax(0, 1fr);
  gap: 20px;
  padding: 24px 0 48px;
  align-items: start;
}

.admin__side {
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  padding: 14px 10px;
}

.admin__title {
  margin: 4px 8px 12px;
  font-size: 20.4px;
}

.admin__menu {
  border-right: none;
}

.admin__empty {
  margin: 8px;
  font-size: 15.6px;
  color: var(--campus-text-secondary);
}

.admin__main {
  min-width: 0;
  background: var(--campus-surface);
  border: 1px solid var(--campus-border);
  border-radius: var(--campus-radius);
  padding: 18px;
}

@media (max-width: 800px) {
  .admin {
    grid-template-columns: 1fr;
  }

  .admin__side {
    padding: 8px;
  }

  .admin__menu {
    display: flex;
    flex-wrap: wrap;
  }
}
</style>
