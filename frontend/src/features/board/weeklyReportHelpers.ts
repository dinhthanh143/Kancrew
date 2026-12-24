import type { WeeklyReportApiDto } from './boardApi'

export const WEEKLY_REPORT_COOLDOWN_SECONDS = 15 * 60

export function computeRemainingCooldownSeconds(
  reports: Pick<WeeklyReportApiDto, 'triggerType' | 'createdAt' | 'cooldownRemainingSeconds'>[],
  nowMs: number = Date.now(),
): number {
  const latestOnDemand = reports.find((r) => r.triggerType === 'ON_DEMAND')
  if (!latestOnDemand) {
    return 0
  }
  const createdMs = new Date(latestOnDemand.createdAt).getTime()
  if (Number.isNaN(createdMs)) {
    return Math.max(0, latestOnDemand.cooldownRemainingSeconds ?? 0)
  }
  const unlockMs = createdMs + WEEKLY_REPORT_COOLDOWN_SECONDS * 1000
  const remaining = Math.ceil((unlockMs - nowMs) / 1000)
  return Math.max(0, remaining)
}

export function formatCooldownLabel(remainingSeconds: number): string {
  if (remainingSeconds <= 0) {
    return 'Chạy lại báo cáo tuần'
  }
  const mins = Math.floor(remainingSeconds / 60)
  const secs = remainingSeconds % 60
  if (mins <= 0) {
    return `Chờ ${secs}s (Cooldown 15p)`
  }
  return `Chờ ${mins}p ${String(secs).padStart(2, '0')}s (Cooldown 15p)`
}
