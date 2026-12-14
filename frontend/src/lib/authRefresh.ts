const AUTH_NO_REFRESH_PATHS = [
  '/auth/login',
  '/auth/register',
  '/auth/refresh',
  '/auth/forgot-password',
  '/auth/reset-password',
  '/auth/oauth/google',
]

export function shouldAttemptRefresh({
  status,
  url,
  retried,
}: {
  status?: number
  url?: string
  retried?: boolean
}): boolean {
  if (status !== 401 || retried) return false
  if (!url) return true
  const normalized = url.toLowerCase()
  return !AUTH_NO_REFRESH_PATHS.some((path) => normalized.includes(path))
}

interface QueuedWaiter {
  resolve: (token: string) => void
  reject: (err: unknown) => void
}

export interface AuthRefreshCoordinatorOptions {
  refreshFn: () => Promise<string>
  onTokenRefreshed: (token: string) => void
  onAuthFailure: () => void
}

export function createAuthRefreshCoordinator({
  refreshFn,
  onTokenRefreshed,
  onAuthFailure,
}: AuthRefreshCoordinatorOptions) {
  let isRefreshing = false
  let queue: QueuedWaiter[] = []

  const flushQueue = (error: unknown, token: string | null) => {
    const waiters = queue
    queue = []
    for (const waiter of waiters) {
      if (token) {
        waiter.resolve(token)
      } else {
        waiter.reject(error)
      }
    }
  }

  const enqueueRefresh = (): Promise<string> => {
    if (isRefreshing) {
      return new Promise<string>((resolve, reject) => {
        queue.push({ resolve, reject })
      })
    }

    isRefreshing = true
    return new Promise<string>((resolve, reject) => {
      queue.push({ resolve, reject })
      refreshFn()
        .then((newToken) => {
          onTokenRefreshed(newToken)
          flushQueue(null, newToken)
        })
        .catch((err) => {
          onAuthFailure()
          flushQueue(err, null)
        })
        .finally(() => {
          isRefreshing = false
        })
    })
  }

  return { enqueueRefresh }
}
