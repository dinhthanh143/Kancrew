import { api } from '../../lib/api'
import type { ApiResponse, PageResponse } from '../../types/api'
import type { AppNotification } from '../../types/kancrew'

export interface NotificationFeedDto {
  notifications: PageResponse<AppNotification>
  unreadCount: number
}

const EMPTY_FEED: NotificationFeedDto = {
  notifications: {
    content: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
    first: true,
    last: true,
    hasNext: false,
    hasPrevious: false,
  },
  unreadCount: 0,
}

export async function fetchNotificationsApi(params?: {
  unreadOnly?: boolean
  page?: number
  size?: number
}): Promise<NotificationFeedDto> {
  const res = await api.get<ApiResponse<NotificationFeedDto>>('/notifications', { params })
  return res.data?.data ?? EMPTY_FEED
}

export async function markNotificationReadApi(notificationId: string): Promise<AppNotification> {
  const res = await api.patch<ApiResponse<AppNotification>>(`/notifications/${notificationId}/read`)
  if (!res.data?.data) throw new Error('Failed to mark notification read')
  return res.data.data
}

export async function markAllNotificationsReadApi(): Promise<{ markedCount: number }> {
  const res = await api.patch<ApiResponse<{ markedCount: number }>>('/notifications/read-all')
  return res.data?.data ?? { markedCount: 0 }
}
