import type { Router } from 'vue-router'

/**
 * 返回上一级：优先按浏览历史后退；直接通过链接打开、没有上一页记录时回退到指定页面。
 */
export function goBack(router: Router, fallback: { name: string }): void {
  const state = window.history.state as { back?: string | null } | null
  if (state && state.back) {
    router.back()
    return
  }
  void router.push(fallback)
}
