import { get, post } from './http'

export interface TokenResponse {
  accessToken: string
  refreshToken: string
  tokenType: string
  expiresIn: number
}

export interface UserMe {
  id: number
  studentNo: string
  nickname: string
  realName?: string
  avatarUrl?: string
  roles: string[]
  permissions: string[]
}

/** 一次性登录码换取令牌（SSO 回调后调用） */
export function exchangeLoginCode(code: string): Promise<TokenResponse> {
  return post<TokenResponse>('/auth/token', { code })
}

export function refreshTokens(refreshToken: string): Promise<TokenResponse> {
  return post<TokenResponse>('/auth/refresh', { refreshToken })
}

export function logoutApi(): Promise<void> {
  return post<void>('/auth/logout')
}

export function fetchMe(): Promise<UserMe> {
  return get<UserMe>('/auth/me')
}
