import { createSlice, type PayloadAction } from '@reduxjs/toolkit'

export type GlobalRole = 'SYSTEM_ADMIN' | 'STANDARD_USER'

export interface AuthUser {
  id: string
  email: string
  fullName: string
  systemRole: GlobalRole
}

interface AuthState {
  user: AuthUser | null
  accessToken: string | null
}

const initialState: AuthState = {
  user: null,
  accessToken: localStorage.getItem('kancrew_access_token'),
}

const authSlice = createSlice({
  name: 'auth',
  initialState,
  reducers: {
    setCredentials(state, action: PayloadAction<{ user: AuthUser; accessToken: string }>) {
      state.user = action.payload.user
      state.accessToken = action.payload.accessToken
      localStorage.setItem('kancrew_access_token', action.payload.accessToken)
    },
    logout(state) {
      state.user = null
      state.accessToken = null
      localStorage.removeItem('kancrew_access_token')
    },
  },
})

export const { setCredentials, logout } = authSlice.actions
export default authSlice.reducer
