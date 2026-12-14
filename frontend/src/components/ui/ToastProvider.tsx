import React, { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { AlertOctagon, AlertTriangle, CheckCircle2, Info, X } from 'lucide-react'
import {
  type ToastInput,
  type ToastItem,
  type ToastVariant,
  createToastItem,
  dismissToast,
  enqueueToast,
  subscribeToast,
} from '../../lib/toastBus'
import { ToastContext, type ToastContextValue } from './toastContext'

const VARIANT_STYLES: Record<
  ToastVariant,
  {
    accent: string
    iconColor: string
    border: string
    Icon: React.ComponentType<{ className?: string; 'aria-hidden'?: boolean }>
  }
> = {
  success: {
    accent: 'border-l-4 border-l-[#3F6212]',
    iconColor: 'text-[#3F6212]',
    border: 'border-[#CBB697]',
    Icon: CheckCircle2,
  },
  info: {
    accent: 'border-l-4 border-l-[#5D4037]',
    iconColor: 'text-[#5D4037]',
    border: 'border-[#CBB697]',
    Icon: Info,
  },
  warning: {
    accent: 'border-l-4 border-l-[#D97706]',
    iconColor: 'text-[#D97706]',
    border: 'border-[#F59E0B]/50',
    Icon: AlertTriangle,
  },
  error: {
    accent: 'border-l-4 border-l-[#B91C1C]',
    iconColor: 'text-[#B91C1C]',
    border: 'border-[#FCA5A5]',
    Icon: AlertOctagon,
  },
}

export function ToastProvider({ children }: { children: React.ReactNode }) {
  const [toasts, setToasts] = useState<ToastItem[]>([])
  const timersRef = useRef<Map<string, number>>(new Map())

  const dismiss = useCallback((id: string) => {
    const timer = timersRef.current.get(id)
    if (timer !== undefined) {
      window.clearTimeout(timer)
      timersRef.current.delete(id)
    }
    setToasts((prev) => dismissToast(prev, id))
  }, [])

  const pushItem = useCallback(
    (item: ToastItem) => {
      setToasts((prev) => enqueueToast(prev, item))
      if (item.durationMs > 0) {
        const timerId = window.setTimeout(() => {
          dismiss(item.id)
        }, item.durationMs)
        timersRef.current.set(item.id, timerId)
      }
      return item.id
    },
    [dismiss],
  )

  useEffect(() => {
    const unsubscribe = subscribeToast((item) => {
      pushItem(item)
    })
    const timers = timersRef.current
    return () => {
      unsubscribe()
      timers.forEach((timerId) => window.clearTimeout(timerId))
      timers.clear()
    }
  }, [pushItem])

  const showToast = useCallback(
    (input: ToastInput) => pushItem(createToastItem(input)),
    [pushItem],
  )

  const value = useMemo<ToastContextValue>(
    () => ({
      showToast,
      dismiss,
      success: (title, description) => showToast({ variant: 'success', title, description }),
      info: (title, description) => showToast({ variant: 'info', title, description }),
      warning: (title, description) => showToast({ variant: 'warning', title, description }),
      error: (title, description) => showToast({ variant: 'error', title, description }),
    }),
    [showToast, dismiss],
  )

  return (
    <ToastContext.Provider value={value}>
      {children}
      <div
        aria-live="polite"
        aria-relevant="additions removals"
        className="fixed bottom-4 right-4 sm:top-16 sm:bottom-auto z-[60] flex flex-col gap-2.5 w-[calc(100vw-2rem)] max-w-sm pointer-events-none"
      >
        {toasts.map((item) => {
          const style = VARIANT_STYLES[item.variant]
          const Icon = style.Icon
          return (
            <div
              key={item.id}
              role={item.variant === 'error' ? 'alert' : 'status'}
              className={`pointer-events-auto rounded-xl bg-[#FFFDF8] border ${style.border} ${style.accent} shadow-lg px-3.5 py-3 flex items-start gap-3 transition-all`}
            >
              <Icon className={`w-5 h-5 shrink-0 mt-0.5 ${style.iconColor}`} aria-hidden={true} />
              <div className="flex-1 min-w-0">
                <p className="text-sm font-semibold text-[#2C1E16] leading-snug">{item.title}</p>
                {item.description && (
                  <p className="text-xs text-[#6B5848] mt-0.5 break-words">{item.description}</p>
                )}
              </div>
              <button
                type="button"
                onClick={() => dismiss(item.id)}
                aria-label="Đóng thông báo"
                className="p-1 rounded-md text-[#6B5848] hover:text-[#2C1E16] hover:bg-[#EFE6D5] cursor-pointer focus-visible:outline-2 focus-visible:outline-[#D97706]"
              >
                <X className="w-4 h-4" aria-hidden={true} />
              </button>
            </div>
          )
        })}
      </div>
    </ToastContext.Provider>
  )
}
