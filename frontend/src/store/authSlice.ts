import { createSlice, type PayloadAction } from '@reduxjs/toolkit'
import type { GlobalRole } from '../types/kancrew'
import { MOCK_USERS } from '../data/mockData'

export interface AuthUser {
  id: string
  username: string
  email: string
  fullName: string
  avatarUrl?: string | null
  systemRole: GlobalRole
}

interface AuthState {
  user: AuthUser | null
  accessToken: string | null
}

// Default to @dinhthanh in draft mode so pages remain inspectable until M1 auth is wired
const defaultUser = MOCK_USERS[0]

const initialState: AuthState = {
  user: {
    id: defaultUser.id,
    username: defaultUser.username,
    email: defaultUser.email,
    fullName: defaultUser.fullName,
    avatarUrl: defaultUser.avatarUrl,
    systemRole: defaultUser.systemRole,
  },
  // Keep accessToken strictly in memory (refresh token lives in HttpOnly cookie)
  accessToken: 'draft-demo-jwt',
}

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setCredentials(state, action: PayloadAction<{ user: AuthUser; accessToken: string }>) {
      state.user = action.payload.user
      state.accessToken = action.payload.accessToken
    },
    updateAccessToken(state, action: PayloadAction<string>) {
      state.accessToken = action.payload
    },
    switchDemoUser(state, action: PayloadAction<string>) {
      if (!import.meta.env.DEV) return
      const found = MOCK_USERS.find((u) => u.username === action.payload)
      if (found) {
        state.user = {
          id: found.id,
          username: found.username,
          email: found.email,
          fullName: found.fullName,
          avatarUrl: found.avatarUrl,
          systemRole: found.systemRole,
        }
        state.accessToken = 'draft-demo-jwt'
      }
    },
    logout(state) {
      state.user = null
      state.accessToken = null
    },
  },
})

export const { setCredentials, updateAccessToken, switchDemoUser, logout } = authSlice.actions
export default authSlice.reducer
