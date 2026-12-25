import axios, { type AxiosRequestConfig, type AxiosResponse } from 'axios'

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

const http = axios.create({
  baseURL: '/api/v1',
  timeout: 15000,
})

http.interceptors.request.use((config) => {
  const token = localStorage.getItem(ACCESS_TOKEN_KEY)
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
  (error) => {
    if (error instanceof ApiError) {
      return Promise.reject(error)
    }
    const status: number | undefined = error?.response?.status
    const body = error?.response?.data as ApiResult | undefined
    if (status === 401) {
      localStorage.removeItem(ACCESS_TOKEN_KEY)
      localStorage.removeItem(REFRESH_TOKEN_KEY)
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
