export const NOTIFICATION_POLL_INTERVAL_MS = 30_000

const TYPE_LABELS: Record<string, string> = {
  COMMENT_MENTION: '@Mention',
  MENTION: '@Mention',
  TASK_OVERDUE: 'Quá hạn',
  TASK_BLOCKED: 'Blocked',
  INVITE: 'Lời mời',
  WEEKLY_REPORT: 'Báo cáo tuần',
}

export function getNotificationTypeLabel(type: string): string {
  return TYPE_LABELS[type] ?? type
}

export function sanitizeNotificationLink(rawLink: string | null | undefined): string {
  if (!rawLink) return '/workspace'
  const trimmed = rawLink.trim()
  if (!trimmed.startsWith('/') || trimmed.startsWith('//')) {
    return '/workspace'
  }
  return trimmed
}

export function formatNotificationRelativeTime(
  isoDate: string,
  nowMs: number = Date.now(),
): string {
  const ms = new Date(isoDate).getTime()
  if (Number.isNaN(ms)) return ''
  const diffSec = Math.max(0, Math.floor((nowMs - ms) / 1000))
  if (diffSec < 60) return 'Vừa xong'
  const mins = Math.floor(diffSec / 60)
  if (mins < 60) return `${mins} phút trước`
  const hours = Math.floor(mins / 60)
  if (hours < 24) return `${hours} giờ trước`
  const days = Math.floor(hours / 24)
  if (days < 7) return `${days} ngày trước`
  return new Date(ms).toLocaleDateString('vi-VN')
}
