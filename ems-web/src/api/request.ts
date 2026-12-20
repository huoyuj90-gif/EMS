import axios, { type AxiosRequestConfig, type AxiosResponse } from 'axios'
import { ElMessage } from 'element-plus'
import router from '@/router'
import { clearAuthCache, getToken } from '@/utils/token'

export interface ApiResult<T> {
  code: number
  message: string
  data: T
}

/** 统一响应：code=0 成功；其余与 HTTP 状态码一致，由拦截器集中提示 */
const service = axios.create({
  baseURL: import.meta.env.VITE_API_BASE || '/api',
  timeout: 15000
})

service.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

service.interceptors.response.use(
  (response: AxiosResponse<ApiResult<unknown>>) => {
    const body = response.data
    if (body && typeof body.code === 'number' && body.code !== 0) {
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return response
  },
  (error) => {
    const status: number | undefined = error.response?.status
    const message: string = error.response?.data?.message || error.message || '网络异常，请稍后重试'

    if (status === 401) {
      clearAuthCache()
      const current = router.currentRoute.value
      if (current.path !== '/login') {
        ElMessage.warning('登录已过期，请重新登录')
        void router.replace({ path: '/login', query: { redirect: current.fullPath } })
      } else {
        ElMessage.error(message)
      }
      return Promise.reject(error)
    }

    ElMessage.error(message)
    return Promise.reject(error)
  }
)

export async function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const response = await service.get<ApiResult<T>>(url, { params })
  return response.data.data
}

export async function post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
  const response = await service.post<ApiResult<T>>(url, data, config)
  return response.data.data
}

export async function put<T>(url: string, data?: unknown): Promise<T> {
  const response = await service.put<ApiResult<T>>(url, data)
  return response.data.data
}

export async function del<T>(url: string): Promise<T> {
  const response = await service.delete<ApiResult<T>>(url)
  return response.data.data
}

export default service
