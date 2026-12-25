import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { exchangeLoginCode, fetchMe, logoutApi, type UserMe } from '@/api/auth'
import { clearTokens, getAccessToken, saveTokens } from '@/api/http'

export const useUserStore = defineStore('user', () => {
  const accessToken = ref<string | null>(getAccessToken())
  const user = ref<UserMe | null>(null)

  const isLoggedIn = computed(() => Boolean(accessToken.value))
  const roles = computed(() => user.value?.roles ?? [])
  const permissions = computed(() => user.value?.permissions ?? [])

  function hasRole(code: string): boolean {
    return roles.value.includes(code)
  }

  function hasPermission(code: string): boolean {
    return permissions.value.includes(code)
  }

  /** 使用一次性登录码换取令牌并加载用户信息 */
  async function loginWithCode(code: string): Promise<UserMe> {
    const tokens = await exchangeLoginCode(code)
    saveTokens(tokens.accessToken, tokens.refreshToken)
    accessToken.value = tokens.accessToken
    return (await loadMe()) as UserMe
  }

  async function loadMe(): Promise<UserMe | null> {
    accessToken.value = getAccessToken()
    if (!accessToken.value) {
      user.value = null
      return null
    }
    user.value = await fetchMe()
    return user.value
  }

  async function logout(): Promise<void> {
    try {
      if (getAccessToken()) {
        await logoutApi()
      }
    } catch {
      // 登出接口异常时仍清理本地令牌
    }
    clearTokens()
    accessToken.value = null
    user.value = null
  }

  return { accessToken, user, isLoggedIn, roles, permissions, hasRole, hasPermission, loginWithCode, loadMe, logout }
})
