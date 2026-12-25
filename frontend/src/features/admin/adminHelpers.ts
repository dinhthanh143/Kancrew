export const MAX_ADMIN_AI_QUOTA = 100_000_000

export function buildDateRangeIsoParams(
  fromDate: string,
  toDate: string,
): { valid: boolean; fromIso?: string; toIso?: string; error?: string } {
  const cleanFrom = fromDate.trim()
  const cleanTo = toDate.trim()

  if (cleanFrom && cleanTo && cleanFrom > cleanTo) {
    return { valid: false, error: 'Ngày bắt đầu không được lớn hơn ngày kết thúc.' }
  }

  let fromIso: string | undefined
  if (cleanFrom) {
    const start = new Date(`${cleanFrom}T00:00:00.000Z`)
    if (Number.isNaN(start.getTime())) {
      return { valid: false, error: 'Ngày bắt đầu không hợp lệ.' }
    }
    fromIso = start.toISOString()
  }

  let toIso: string | undefined
  if (cleanTo) {
    const end = new Date(`${cleanTo}T23:59:59.999Z`)
    if (Number.isNaN(end.getTime())) {
      return { valid: false, error: 'Ngày kết thúc không hợp lệ.' }
    }
    toIso = end.toISOString()
  }

  return { valid: true, fromIso, toIso }
}

export function validateAiQuotaInput(
  rawQuota: string,
): { valid: boolean; quota?: number; error?: string } {
  const trimmed = rawQuota.trim()
  if (!trimmed || !/^\d+$/.test(trimmed)) {
    return { valid: false, error: 'Quota phải là số nguyên không âm.' }
  }
  const value = Number(trimmed)
  if (!Number.isSafeInteger(value) || value < 0 || value > MAX_ADMIN_AI_QUOTA) {
    return {
      valid: false,
      error: `Quota hợp lệ từ 0 đến ${MAX_ADMIN_AI_QUOTA.toLocaleString()} tokens.`,
    }
  }
  return { valid: true, quota: value }
}

export function formatAuditMetadataSummary(
  metadata: Record<string, unknown> | null | undefined,
): string {
  if (!metadata || Object.keys(metadata).length === 0) {
    return '—'
  }
  return Object.entries(metadata)
    .map(([key, val]) => `${key}: ${typeof val === 'object' ? JSON.stringify(val) : String(val)}`)
    .join(' · ')
}
