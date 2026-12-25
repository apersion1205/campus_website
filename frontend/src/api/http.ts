import axios, {
  type AxiosRequestConfig,
  type AxiosResponse,
  type InternalAxiosRequestConfig,
} from 'axios'

/** 后端统一响应体 */
export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
  timestamp: number
}

/** 统一分页响应体 */
export interface PageResult<T> {
  records: T[]
  total: number
  page: number
  size: number
}

export class ApiError extends Error {
  readonly code: number

  constructor(code: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.code = code
  }
}

export const ACCESS_TOKEN_KEY = 'campus_access_token'
export const REFRESH_TOKEN_KEY = 'campus_refresh_token'

export function getAccessToken(): string | null {
  return localStorage.getItem(ACCESS_TOKEN_KEY)
}

export function getRefreshToken(): string | null {
  return localStorage.getItem(REFRESH_TOKEN_KEY)
}

export function saveTokens(accessToken: string, refreshToken: string): void {
  localStorage.setItem(ACCESS_TOKEN_KEY, accessToken)
  localStorage.setItem(REFRESH_TOKEN_KEY, refreshToken)
}

export function clearTokens(): void {
  localStorage.removeItem(ACCESS_TOKEN_KEY)
  localStorage.removeItem(REFRESH_TOKEN_KEY)
}

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
})

/** 不带拦截器的实例，仅用于刷新令牌，避免递归触发 401 处理 */
const bare = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
})

interface RefreshResponse {
  accessToken: string
  refreshToken: string
}

let refreshPromise: Promise<string | null> | null = null

async function refreshAccessToken(): Promise<string | null> {
  const refreshToken = getRefreshToken()
  if (!refreshToken) {
    return null
  }
  try {
    const response = await bare.post<ApiResult<RefreshResponse>>('/auth/refresh', { refreshToken })
    if (response.data.code !== 0 || !response.data.data) {
      return null
    }
    saveTokens(response.data.data.accessToken, response.data.data.refreshToken)
    return response.data.data.accessToken
  } catch {
    return null
  }
}

function redirectToLogin(): void {
  clearTokens()
  const { pathname, search } = window.location
  if (pathname !== '/login' && pathname !== '/auth/callback') {
    window.location.href = `/login?redirect=${encodeURIComponent(pathname + search)}`
  }
}

http.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response: AxiosResponse<ApiResult>) => {
    const body = response.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      return Promise.reject(new ApiError(body.code, body.message || '请求失败'))
    }
    return response
  },
  async (error) => {
    if (error instanceof ApiError) {
      return Promise.reject(error)
    }
    const config = error?.config as (InternalAxiosRequestConfig & { _retry?: boolean }) | undefined
    const status: number | undefined = error?.response?.status
    const url: string = config?.url ?? ''

    // Access Token 过期：用 Refresh Token 换新令牌后重试一次原请求（并发请求共享同一次刷新）
    if (
      status === 401 &&
      config &&
      !config._retry &&
      !url.startsWith('/auth/refresh') &&
      !url.startsWith('/auth/token') &&
      getRefreshToken()
    ) {
      config._retry = true
      refreshPromise = refreshPromise ?? refreshAccessToken().finally(() => (refreshPromise = null))
      const newToken = await refreshPromise
      if (newToken) {
        config.headers.Authorization = `Bearer ${newToken}`
        return http.request(config)
      }
    }

    const body = error?.response?.data as ApiResult | undefined
    if (status === 401) {
      redirectToLogin()
    }
    const code = body?.code ?? status ?? -1
    const message = body?.message ?? error?.message ?? '网络异常，请稍后重试'
    return Promise.reject(new ApiError(code, message))
  },
)

export async function get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.get<ApiResult<T>>(url, config)
  return response.data.data
}

export async function post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.post<ApiResult<T>>(url, data, config)
  return response.data.data
}

export async function put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.put<ApiResult<T>>(url, data, config)
  return response.data.data
}

export async function del<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
  const response = await http.delete<ApiResult<T>>(url, config)
  return response.data.data
}

export default http
