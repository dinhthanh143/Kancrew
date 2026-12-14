import { createContext, useContext } from 'react'
import type { ToastInput } from '../../lib/toastBus'

export interface ToastContextValue {
  showToast: (input: ToastInput) => string
  dismiss: (id: string) => void
  success: (title: string, description?: string) => string
  info: (title: string, description?: string) => string
  warning: (title: string, description?: string) => string
  error: (title: string, description?: string) => string
}

export const ToastContext = createContext<ToastContextValue | null>(null)

export function useToast(): ToastContextValue {
  const ctx = useContext(ToastContext)
  if (!ctx) {
    throw new Error('useToast must be used within a ToastProvider')
  }
  return ctx
}
