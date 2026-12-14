import { configureStore } from '@reduxjs/toolkit'
import authReducer from './authSlice'
import kancrewReducer from './kancrewSlice'

export const store = configureStore({
  reducer: {
    auth: authReducer,
    kancrew: kancrewReducer,
  },
})

export type RootState = ReturnType<typeof store.getState>
export type AppDispatch = typeof store.dispatch
