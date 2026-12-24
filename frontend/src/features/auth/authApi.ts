import type { InternalAxiosRequestConfig } from 'axios'
import { api } from '../../lib/api'
import type { ApiResponse } from '../../types/api'
import type { GlobalRole } from '../../types/kancrew'

export interface UsernameAvailability {
  username: string
  available: boolean
  reason?: 'INVALID_FORMAT' | 'RESERVED_USERNAME' | 'ALREADY_TAKEN'
}

export interface AuthUserDto {
  id: string
  username: string
  email: string
  fullName: string
  avatarUrl?: string | null
  systemRole: GlobalRole
  status: 'ACTIVE' | 'SUSPENDED'
  emailVerified: boolean
  onboardingCompleted: boolean
}

export interface AuthTokenResponseDto {
  accessToken: string
  expiresInSeconds: number
  user: AuthUserDto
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

export async function authenticateWithGoogleCode(
  code: string,
  redirectUri: string,
): Promise<AuthTokenResponseDto> {
  const config = { _skipAuth: true } as InternalAxiosRequestConfig & { _skipAuth?: boolean }
  const res = await api.post<ApiResponse<AuthTokenResponseDto>>(
    '/auth/google',
    { code, redirectUri },
    config,
  )
  if (!res.data?.data) {
    throw new Error('Missing auth payload from Google login')
  }
  return res.data.data
}

export async function completeGoogleOnboarding(username: string): Promise<AuthTokenResponseDto> {
  const res = await api.post<ApiResponse<AuthTokenResponseDto>>('/auth/google/onboarding', {
    username,
  })
  if (!res.data?.data) {
    throw new Error('Missing auth payload from onboarding')
  }
  return res.data.data
}

export async function verifyEmailApi(token: string): Promise<void> {
  const config = { _skipAuth: true } as InternalAxiosRequestConfig & { _skipAuth?: boolean }
  await api.post<ApiResponse<void>>('/auth/verify-email', { token }, config)
}
