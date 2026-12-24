import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  WEEKLY_REPORT_COOLDOWN_SECONDS,
  computeRemainingCooldownSeconds,
  formatCooldownLabel,
} from '../src/features/board/weeklyReportHelpers.ts'

describe('weeklyReportHelpers 15-minute cooldown & formatting (M5.3)', () => {
  it('computes exact remaining cooldown from latest ON_DEMAND report ignoring SCHEDULED reports', () => {
    const nowMs = Date.parse('2026-12-24T10:10:00Z')
    const reports = [
      {
        triggerType: 'SCHEDULED' as const,
        createdAt: '2026-12-24T10:09:00Z',
        cooldownRemainingSeconds: 0,
      },
      {
        triggerType: 'ON_DEMAND' as const,
        createdAt: '2026-12-24T10:00:00Z', // 10m ago -> 300s remaining
        cooldownRemainingSeconds: 300,
      },
    ]

    assert.equal(computeRemainingCooldownSeconds(reports, nowMs), 300)
    assert.equal(
      computeRemainingCooldownSeconds(
        reports,
        Date.parse('2026-12-24T10:00:00Z') + WEEKLY_REPORT_COOLDOWN_SECONDS * 1000 + 1000,
      ),
      0,
    )
    assert.equal(computeRemainingCooldownSeconds([], nowMs), 0)
  })

  it('formats cooldown button label cleanly in Vietnamese', () => {
    assert.equal(formatCooldownLabel(0), 'Chạy lại báo cáo tuần')
    assert.equal(formatCooldownLabel(45), 'Chờ 45s (Cooldown 15p)')
    assert.equal(formatCooldownLabel(605), 'Chờ 10p 05s (Cooldown 15p)')
  })
})
