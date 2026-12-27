/** 登录成功后的默认落地页：首页 */
export const DEFAULT_LOGIN_REDIRECT = '/'

/**
 * 解析登录后的站内回跳地址：仅允许站内相对路径，缺省回到首页，
 * 避免开放重定向以及回到登录/回调页造成循环。
 */
export function resolveLoginRedirect(raw: unknown): string {
  if (typeof raw !== 'string') {
    return DEFAULT_LOGIN_REDIRECT
  }
  const value = raw.trim()
  if (!value.startsWith('/') || value.startsWith('//') || value.startsWith('/\\') || value.includes('\\')) {
    return DEFAULT_LOGIN_REDIRECT
  }
  if (value === '/login' || value.startsWith('/login?') || value.startsWith('/auth/callback')) {
    return DEFAULT_LOGIN_REDIRECT
  }
  return value
}
