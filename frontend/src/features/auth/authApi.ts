import type { InternalAxiosRequestConfig } from 'axios'
import { api } from '../../lib/api'
import type { ApiResponse } from '../../types/api'

export interface UsernameAvailability {
  username: string
  available: boolean
  reason?: 'INVALID_FORMAT' | 'RESERVED_USERNAME' | 'ALREADY_TAKEN'
}

export async function checkUsernameAvailability(
  username: string,
): Promise<UsernameAvailability | null> {
  try {
    const config = {
      params: { username },
      _skipAuth: true,
    } as InternalAxiosRequestConfig & { _skipAuth?: boolean }
    const res = await api.get<ApiResponse<UsernameAvailability>>('/auth/check-username', config)
    return res.data?.data ?? null
  } catch {
    return null
  }
}
