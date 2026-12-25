import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  MAX_ADMIN_AI_QUOTA,
  buildDateRangeIsoParams,
  formatAuditMetadataSummary,
  validateAiQuotaInput,
} from '../src/features/admin/adminHelpers.ts'

describe('adminHelpers date range, quota validation & audit formatting (M7.2)', () => {
  it('validates date range boundaries and generates UTC ISO bounds', () => {
    const ok = buildDateRangeIsoParams('2026-12-01', '2026-12-26')
    assert.equal(ok.valid, true)
    assert.equal(ok.fromIso, '2026-12-01T00:00:00.000Z')
    assert.equal(ok.toIso, '2026-12-26T23:59:59.999Z')

    const inverted = buildDateRangeIsoParams('2026-12-26', '2026-12-01')
    assert.equal(inverted.valid, false)
    assert.ok(inverted.error)

    const empty = buildDateRangeIsoParams('', '')
    assert.equal(empty.valid, true)
    assert.equal(empty.fromIso, undefined)
    assert.equal(empty.toIso, undefined)
  })

  it('validates AI monthly quota bounds synchronized with backend', () => {
    assert.equal(validateAiQuotaInput('-10').valid, false)
    assert.equal(validateAiQuotaInput('12.5').valid, false)
    assert.equal(validateAiQuotaInput(String(MAX_ADMIN_AI_QUOTA + 1)).valid, false)

    const valid = validateAiQuotaInput('250000')
    assert.equal(valid.valid, true)
    assert.equal(valid.quota, 250000)
  })

  it('formats JSONB audit metadata safely', () => {
    assert.equal(formatAuditMetadataSummary(null), '—')
    assert.equal(
      formatAuditMetadataSummary({ username: 'hoangnam', newStatus: 'SUSPENDED' }),
      'username: hoangnam · newStatus: SUSPENDED',
    )
  })
})
