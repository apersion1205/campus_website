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

export interface SsoConfig {
  mockEnabled: boolean
  /** 是否启用正方教务账号登录（campus.jw.mode=zf 时为 true） */
  jwLoginEnabled?: boolean
}

/** 当前环境是否开放模拟登录入口（仅开发/演示环境） */
export function fetchSsoConfig(): Promise<SsoConfig> {
  return get<SsoConfig>('/auth/sso/config')
}

/** 模拟统一身份认证登录：按学号自动建号并返回一次性登录码（仅开发/演示环境） */
export function mockLogin(studentNo: string, realName?: string): Promise<{ code: string }> {
  return post<{ code: string }>('/auth/sso/mock-login', { studentNo, realName })
}

/** 正方教务账号登录：教务系统验证通过即登录本平台，返回一次性登录码（仅 campus.jw.mode=zf 时可用） */
export function jwLogin(username: string, password: string): Promise<{ code: string }> {
  return post<{ code: string }>('/auth/sso/jw-login', { username, password })
}
