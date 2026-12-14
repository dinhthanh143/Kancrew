import axios, { type InternalAxiosRequestConfig } from 'axios'
import { createAuthRefreshCoordinator, shouldAttemptRefresh } from './authRefresh'
import { notify } from './toastBus'
import type { ApiResponse } from '../types/api'

interface RetryableRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean
  _skipAuth?: boolean
}

export interface ApiAuthAdapter {
  getAccessToken: () => string | null
  onTokenRefreshed: (accessToken: string) => void
  onAuthFailure: () => void
}

let authAdapter: ApiAuthAdapter = {
  getAccessToken: () => null,
  onTokenRefreshed: () => {},
  onAuthFailure: () => {},
}

export function configureApiAuth(adapter: ApiAuthAdapter): void {
  authAdapter = adapter
}

export const api = axios.create({
  baseURL: '/api/v1',
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
})

const refreshClient = axios.create({
  baseURL: '/api/v1',
  withCredentials: true,
  headers: {
    'Content-Type': 'application/json',
  },
})

interface RefreshPayload {
  accessToken: string
}

const refreshCoordinator = createAuthRefreshCoordinator({
  refreshFn: async () => {
    const res = await refreshClient.post<ApiResponse<RefreshPayload>>('/auth/refresh')
    const token = res.data?.data?.accessToken
    if (!token) {
      throw new Error('Missing access token in refresh response')
    }
    return token
  },
  onTokenRefreshed: (newToken) => {
    authAdapter.onTokenRefreshed(newToken)
  },
  onAuthFailure: () => {
    authAdapter.onAuthFailure()
    notify.warning('Phiên đăng nhập đã hết hạn', 'Vui lòng đăng nhập lại để tiếp tục.')
  },
})

api.interceptors.request.use((config) => {
  const retryConfig = config as RetryableRequestConfig
  if (retryConfig._skipAuth) return config

  const token = authAdapter.getAccessToken()
  if (token && !config.headers.Authorization) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error?.config as RetryableRequestConfig | undefined
    const status = error?.response?.status as number | undefined

    if (
      !originalRequest ||
      !shouldAttemptRefresh({
        status,
        url: originalRequest.url,
        retried: originalRequest._retry,
      })
    ) {
      return Promise.reject(error)
    }

    originalRequest._retry = true
    const newAccessToken = await refreshCoordinator.enqueueRefresh()
    originalRequest.headers.Authorization = `Bearer ${newAccessToken}`
    return api(originalRequest)
  },
)
