export type ToastVariant = 'success' | 'info' | 'warning' | 'error'

export interface ToastInput {
  variant: ToastVariant
  title: string
  description?: string
  durationMs?: number
}

export interface ToastItem {
  id: string
  variant: ToastVariant
  title: string
  description?: string
  durationMs: number
}

export const MAX_VISIBLE_TOASTS = 4
export const DEFAULT_TOAST_DURATION_MS = 4500
export const ERROR_TOAST_DURATION_MS = 6000

let toastSeq = 0

export function createToastItem(input: ToastInput): ToastItem {
  toastSeq += 1
  const defaultDuration =
    input.variant === 'error' ? ERROR_TOAST_DURATION_MS : DEFAULT_TOAST_DURATION_MS
  return {
    id: `toast-${Date.now()}-${toastSeq}`,
    variant: input.variant,
    title: input.title,
    description: input.description,
    durationMs: input.durationMs ?? defaultDuration,
  }
}

export function enqueueToast(list: ToastItem[], item: ToastItem): ToastItem[] {
  const next = [...list, item]
  if (next.length <= MAX_VISIBLE_TOASTS) return next
  return next.slice(next.length - MAX_VISIBLE_TOASTS)
}

export function dismissToast(list: ToastItem[], id: string): ToastItem[] {
  return list.filter((item) => item.id !== id)
}

type ToastListener = (item: ToastItem) => void
const listeners = new Set<ToastListener>()

export function subscribeToast(listener: ToastListener): () => void {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function emitToast(input: ToastInput): ToastItem {
  const item = createToastItem(input)
  listeners.forEach((listener) => listener(item))
  return item
}

export const notify = {
  success: (title: string, description?: string) =>
    emitToast({ variant: 'success', title, description }),
  info: (title: string, description?: string) =>
    emitToast({ variant: 'info', title, description }),
  warning: (title: string, description?: string) =>
    emitToast({ variant: 'warning', title, description }),
  error: (title: string, description?: string) =>
    emitToast({ variant: 'error', title, description }),
}
