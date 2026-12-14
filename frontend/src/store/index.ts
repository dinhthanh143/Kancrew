import { configureStore } from '@reduxjs/toolkit'
import authReducer, { logout, updateAccessToken } from './authSlice'
import kancrewReducer from './kancrewSlice'
import { configureApiAuth } from '../lib/api'

export const store = configureStore({
  reducer: {
    auth: authReducer,
    kancrew: kancrewReducer,
  },
})

configureApiAuth({
  getAccessToken: () => store.getState().auth.accessToken,
  onTokenRefreshed: (accessToken) => {
    store.dispatch(updateAccessToken(accessToken))
  },
  onAuthFailure: () => {
    store.dispatch(logout())
  },
})

export type RootState = ReturnType<typeof store.getState>
export type AppDispatch = typeof store.dispatch
