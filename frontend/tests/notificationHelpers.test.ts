import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  formatNotificationRelativeTime,
  getNotificationTypeLabel,
  sanitizeNotificationLink,
} from '../src/features/notifications/notificationHelpers.ts'

describe('notificationHelpers safe links & formatting (M6.1)', () => {
  it('blocks external/protocol-relative links and allows internal relative routes', () => {
    assert.equal(sanitizeNotificationLink('/projects/p1/board?task=t1'), '/projects/p1/board?task=t1')
    assert.equal(sanitizeNotificationLink('https://evil.example'), '/workspace')
    assert.equal(sanitizeNotificationLink('//evil.example/phish'), '/workspace')
    assert.equal(sanitizeNotificationLink('javascript:alert(1)'), '/workspace')
    assert.equal(sanitizeNotificationLink(null), '/workspace')
  })

  it('formats Vietnamese relative timestamps and type badges cleanly', () => {
    const nowMs = Date.parse('2026-12-25T10:00:00Z')
    assert.equal(formatNotificationRelativeTime('2026-12-25T09:59:30Z', nowMs), 'Vừa xong')
    assert.equal(formatNotificationRelativeTime('2026-12-25T09:45:00Z', nowMs), '15 phút trước')
    assert.equal(formatNotificationRelativeTime('2026-12-25T07:00:00Z', nowMs), '3 giờ trước')
    assert.equal(formatNotificationRelativeTime('2026-12-23T10:00:00Z', nowMs), '2 ngày trước')

    assert.equal(getNotificationTypeLabel('COMMENT_MENTION'), '@Mention')
    assert.equal(getNotificationTypeLabel('TASK_BLOCKED'), 'Blocked')
  })
})
