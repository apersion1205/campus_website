import { computed, ref } from 'vue'
import { defineStore } from 'pinia'

import { ACCESS_TOKEN_KEY, REFRESH_TOKEN_KEY } from '@/api/http'

export interface UserInfo {
  id: string
  nickname: string
  avatarUrl?: string
  roles: string[]
  permissions: string[]
}

/**
 * 用户登录态占位实现：M1 里程碑接入统一身份认证后补齐 /auth/me、刷新令牌等逻辑。
 */
export const useUserStore = defineStore('user', () => {
  const token = ref<string | null>(localStorage.getItem(ACCESS_TOKEN_KEY))
  const user = ref<UserInfo | null>(null)

  const isLoggedIn = computed(() => Boolean(token.value))

  function setTokens(accessToken: string, refreshToken?: string) {
    token.value = accessToken
    localStorage.setItem(ACCESS_TOKEN_KEY, accessToken)
    if (refreshToken) {
      localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken)
    }
  }

  function setUser(info: UserInfo | null) {
    user.value = info
  }

  function logout() {
    token.value = null
    user.value = null
    localStorage.removeItem(ACCESS_TOKEN_KEY)
    localStorage.removeItem(REFRESH_TOKEN_KEY)
  }

  return { token, user, isLoggedIn, setTokens, setUser, logout }
})
