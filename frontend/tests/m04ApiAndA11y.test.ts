import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import {
  createAuthRefreshCoordinator,
  shouldAttemptRefresh,
} from '../src/lib/authRefresh.ts'
import { extractApiError } from '../src/lib/apiError.ts'

describe('authRefresh coordinator (401 single-flight + request queue)', () => {
  it('skips refresh for public auth endpoints and already-retried requests', () => {
    assert.equal(shouldAttemptRefresh({ status: 401, url: '/projects', retried: false }), true)
    assert.equal(shouldAttemptRefresh({ status: 401, url: '/projects', retried: true }), false)
    assert.equal(shouldAttemptRefresh({ status: 401, url: '/auth/login', retried: false }), false)
    assert.equal(shouldAttemptRefresh({ status: 401, url: '/auth/refresh', retried: false }), false)
    assert.equal(shouldAttemptRefresh({ status: 401, url: '/auth/register', retried: false }), false)
    assert.equal(shouldAttemptRefresh({ status: 403, url: '/projects', retried: false }), false)
  })

  it('queues concurrent 401 requests and calls refreshFn exactly once', async () => {
    let refreshCalls = 0
    let refreshedToken: string | null = null
    let releaseRefresh!: (token: string) => void

    const coordinator = createAuthRefreshCoordinator({
      refreshFn: () => {
        refreshCalls += 1
        return new Promise<string>((resolve) => {
          releaseRefresh = resolve
        })
      },
      onTokenRefreshed: (token) => {
        refreshedToken = token
      },
      onAuthFailure: () => {
        throw new Error('onAuthFailure should not be called')
      },
    })

    const p1 = coordinator.enqueueRefresh()
    const p2 = coordinator.enqueueRefresh()
    const p3 = coordinator.enqueueRefresh()

    assert.equal(refreshCalls, 1)
    releaseRefresh('fresh-jwt-token')

    const tokens = await Promise.all([p1, p2, p3])
    assert.deepEqual(tokens, ['fresh-jwt-token', 'fresh-jwt-token', 'fresh-jwt-token'])
    assert.equal(refreshedToken, 'fresh-jwt-token')
  })

  it('rejects all queued callers, notifies failure once, and resets lock when refresh fails', async () => {
    let refreshCalls = 0
    let failureCalls = 0

    const coordinator = createAuthRefreshCoordinator({
      refreshFn: async () => {
        refreshCalls += 1
        if (refreshCalls === 1) {
          throw new Error('Refresh expired')
        }
        return 'recovered-jwt'
      },
      onTokenRefreshed: () => {},
      onAuthFailure: () => {
        failureCalls += 1
      },
    })

    const p1 = coordinator.enqueueRefresh()
    const p2 = coordinator.enqueueRefresh()

    await assert.rejects(p1, /Refresh expired/)
    await assert.rejects(p2, /Refresh expired/)
    assert.equal(failureCalls, 1)

    // Lock must be released so a subsequent login + refresh attempt works
    const recovered = await coordinator.enqueueRefresh()
    assert.equal(recovered, 'recovered-jwt')
    assert.equal(refreshCalls, 2)
  })
})

describe('extractApiError', () => {
  it('maps backend ApiResponse error and fieldErrors into fieldErrorMap', () => {
    const axiosLikeError = {
      response: {
        status: 400,
        data: {
          success: false,
          error: {
            code: 'VALIDATION_ERROR',
            message: 'Validation failed',
            traceId: 'trace-xyz',
            timestamp: '2026-12-14T00:00:00Z',
            fieldErrors: [
              { field: 'username', message: 'Tên đăng nhập không hợp lệ', code: 'Pattern' },
              { field: 'password', message: 'Mật khẩu tối thiểu 8 ký tự', code: 'Size' },
            ],
          },
        },
      },
    }

    const parsed = extractApiError(axiosLikeError)
    assert.equal(parsed.status, 400)
    assert.equal(parsed.code, 'VALIDATION_ERROR')
    assert.equal(parsed.traceId, 'trace-xyz')
    assert.deepEqual(parsed.fieldErrorMap, {
      username: 'Tên đăng nhập không hợp lệ',
      password: 'Mật khẩu tối thiểu 8 ký tự',
    })
  })

  it('provides safe fallback when server response is absent', () => {
    const parsed = extractApiError(new Error('Network Error'))
    assert.equal(parsed.status, 0)
    assert.equal(parsed.code, 'NETWORK_ERROR')
    assert.deepEqual(parsed.fieldErrors, [])
    assert.deepEqual(parsed.fieldErrorMap, {})
  })
})
