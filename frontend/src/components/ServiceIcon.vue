<script setup lang="ts">
import { computed, ref, watch } from 'vue'

/**
 * 常用服务图标：优先展示后台配置的 iconUrl 或内置的官方 Logo（校徽 / 正方 / DeepSeek / Gitee / GitHub），
 * 官方 Logo 加载失败或暂无官方素材时，回退为按服务名称/分类匹配的内置线性 SVG 图标。
 */
const props = defineProps<{
  name: string
  url?: string
  category?: string
  iconUrl?: string
}>()

type IconKey =
  | 'jw'
  | 'jwc'
  | 'portal'
  | 'bsdt'
  | 'ai'
  | 'git'
  | 'github'
  | 'terminal'
  | 'campus'
  | 'tool'
  | 'dev'

// 官方 Logo 静态资源（frontend/public/logos，均取自各服务官方站点）
const OFFICIAL_LOGOS: Partial<Record<IconKey, string>> = {
  jw: '/logos/jwgl.png', // 正方教学管理信息服务平台
  jwc: '/logos/hebeu.png', // 学校校徽
  portal: '/logos/hebeu.png', // 融合门户（校外不可访问，使用校徽）
  bsdt: '/logos/hebeu.png', // 一网通办（校外不可访问，使用校徽）
  ai: '/logos/deepseek.png', // DeepSeek 鲸鱼图标
  git: '/logos/gitee.png', // Gitee
  github: '/logos/github.svg', // GitHub
}

const iconKey = computed<IconKey>(() => {
  const text = `${props.name || ''} ${props.url || ''}`.toLowerCase()
  if (text.includes('教务处') || text.includes('jiaowu')) return 'jwc'
  if (text.includes('教务') || text.includes('教学管理') || text.includes('jwgl')) return 'jw'
  if (text.includes('融合') || text.includes('portal')) return 'portal'
  if (text.includes('一网通办') || text.includes('bsdt') || text.includes('办事')) return 'bsdt'
  if (text.includes('deepseek') || text.includes('ai')) return 'ai'
  // CodeServer 的官方地址托管在 github.com/coder/code-server，需先于 GitHub / Git 关键词判断
  if (text.includes('codeserver') || text.includes('code-server') || text.includes('vscode') || text.includes('coder')) {
    return 'terminal'
  }
  if (text.includes('github')) return 'github'
  if (text.includes('gitee') || text.includes('git')) return 'git'
  if (props.category === 'DEV') return 'dev'
  if (props.category === 'TOOL') return 'tool'
  return 'campus'
})

const logoSrc = computed(() => props.iconUrl?.trim() || OFFICIAL_LOGOS[iconKey.value] || '')

// 官方 Logo 加载失败（404 / 网络异常）时自动回退到内置 SVG
const logoFailed = ref(false)
watch(
  () => [props.iconUrl, iconKey.value],
  () => {
    logoFailed.value = false
  },
)
</script>

<template>
  <img
    v-if="logoSrc && !logoFailed"
    class="service-logo"
    :src="logoSrc"
    :alt="`${name} 图标`"
    loading="lazy"
    @error="logoFailed = true"
  />
  <svg
    v-else
    class="service-icon"
    viewBox="0 0 24 24"
    width="20"
    height="20"
    fill="none"
    stroke="currentColor"
    stroke-width="1.9"
    stroke-linecap="round"
    stroke-linejoin="round"
    aria-hidden="true"
  >
    <!-- 教务系统：学士帽 -->
    <template v-if="iconKey === 'jw'">
      <path d="M22 10 12 5 2 10l10 5 10-5Z" />
      <path d="M6 12.5V17c0 1.7 2.7 3 6 3s6-1.3 6-3v-4.5" />
      <path d="M22 10v6" />
    </template>
    <!-- 教务处：文档 -->
    <template v-else-if="iconKey === 'jwc'">
      <rect x="5" y="3" width="14" height="18" rx="2" />
      <path d="M9 8h6M9 12h6M9 16h4" />
    </template>
    <!-- 融合门户：地球 -->
    <template v-else-if="iconKey === 'portal'">
      <circle cx="12" cy="12" r="9" />
      <path d="M3 12h18" />
      <path d="M12 3c2.5 2.4 3.8 5.4 3.8 9s-1.3 6.6-3.8 9c-2.5-2.4-3.8-5.4-3.8-9S9.5 5.4 12 3Z" />
    </template>
    <!-- 一网通办：勾选 -->
    <template v-else-if="iconKey === 'bsdt'">
      <circle cx="12" cy="12" r="9" />
      <path d="m8 12 3 3 5-6" />
    </template>
    <!-- AI 助手：星芒 -->
    <template v-else-if="iconKey === 'ai'">
      <path d="M11 3l1.7 4.8L17.5 9.5l-4.8 1.7L11 16l-1.7-4.8L4.5 9.5l4.8-1.7L11 3Z" />
      <path d="M18.5 14.5l.8 2.2 2.2.8-2.2.8-.8 2.2-.8-2.2-2.2-.8 2.2-.8.8-2.2Z" />
    </template>
    <!-- GitHub：代码尖括号 -->
    <template v-else-if="iconKey === 'github'">
      <path d="m8 6-6 6 6 6" />
      <path d="m16 6 6 6-6 6" />
    </template>
    <!-- Gitee：分支 -->
    <template v-else-if="iconKey === 'git'">
      <circle cx="6" cy="5" r="2" />
      <circle cx="6" cy="19" r="2" />
      <circle cx="18" cy="8" r="2" />
      <path d="M6 7v10" />
      <path d="M18 10c0 3-4 3-6 3s-6 0-6 2" />
    </template>
    <!-- CodeServer：终端显示器 -->
    <template v-else-if="iconKey === 'terminal'">
      <rect x="3" y="4" width="18" height="13" rx="2" />
      <path d="M8 21h8M12 17v4" />
      <path d="m9 8-2 2.5L9 13M13 8l2 2.5L13 13" />
    </template>
    <!-- 开发工具兜底 -->
    <template v-else-if="iconKey === 'dev'">
      <path d="m8 7-5 5 5 5" />
      <path d="m16 7 5 5-5 5" />
      <path d="m14 4-4 16" />
    </template>
    <!-- 实用工具兜底 -->
    <template v-else-if="iconKey === 'tool'">
      <path d="M14.5 6.5a4 4 0 0 0 5 5l-9.5 9.5a2.1 2.1 0 0 1-3-3L16.5 8.5" />
      <path d="M14.5 6.5 17 4l3 3-2.5 2.5" />
    </template>
    <!-- 校园服务兜底：建筑 -->
    <template v-else>
      <path d="M3 21h18" />
      <path d="M5 21V9l7-5 7 5v12" />
      <path d="M9 21v-6h6v6" />
    </template>
  </svg>
</template>

<style scoped>
.service-icon,
.service-logo {
  display: block;
}

.service-logo {
  width: 22px;
  height: 22px;
  object-fit: contain;
}
</style>
