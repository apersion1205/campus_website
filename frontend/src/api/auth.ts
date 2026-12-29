import { get, post, put } from './http'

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
  college?: string
  major?: string
  avatarUrl?: string
  qq?: string
  signature?: string
  showCollegeMajor?: boolean
  showActivity?: boolean
  roles: string[]
  permissions: string[]
}

export interface ProfileUpdatePayload {
  nickname: string
  qq?: string
  signature?: string
  showCollegeMajor?: boolean
  showActivity?: boolean
}

/** 修改个人资料（昵称、QQ 号、个性签名） */
export function updateProfile(payload: ProfileUpdatePayload): Promise<UserMe> {
  return put<UserMe>('/users/me', payload)
}

/** 上传头像 */
export function uploadAvatar(file: File): Promise<UserMe> {
  const form = new FormData()
  form.append('file', file, file.name)
  return post<UserMe>('/users/me/avatar', form)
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
  /** 是否启用正方教务账号登录 */
  jwLoginEnabled?: boolean
  /** 是否已配置 QQ 邮箱验证码登录（发件邮箱已配置时为 true） */
  qqMailLoginEnabled?: boolean
}

export function fetchSsoConfig(): Promise<SsoConfig> {
  return get<SsoConfig>('/auth/sso/config')
}

/** 正方教务账号登录：教务系统验证通过即登录本平台，返回一次性登录码 */
export function jwLogin(username: string, password: string): Promise<{ code: string }> {
  return post<{ code: string }>('/auth/sso/jw-login', { username, password })
}

export interface MailCodeSentResponse {
  emailHint: string
  cooldownSeconds: number
  expiresInSeconds: number
}

/** 向已绑定 QQ 号对应的 QQ 邮箱发送登录验证码 */
export function sendQqMailCode(qq: string): Promise<MailCodeSentResponse> {
  return post<MailCodeSentResponse>('/auth/sso/qq-mail/send-code', { qq })
}

/** QQ 邮箱验证码登录：校验通过后返回一次性登录码 */
export function qqMailLogin(qq: string, code: string): Promise<{ code: string }> {
  return post<{ code: string }>('/auth/sso/qq-mail/login', { qq, code })
}
