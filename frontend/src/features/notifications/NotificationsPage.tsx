import { useEffect, useState } from 'react'
import { Bell, Check, CheckCheck, ChevronLeft, ChevronRight, ExternalLink } from 'lucide-react'
import { useNavigate } from 'react-router-dom'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { markAllNotificationsRead, markNotificationRead } from '../../store/kancrewSlice'
import type { AppNotification } from '../../types/kancrew'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'
import { EmptyState, TaskListSkeleton } from '../../components/ui/LoadingAndEmpty'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  fetchNotificationsApi,
  markAllNotificationsReadApi,
  markNotificationReadApi,
} from './notificationApi'
import {
  formatNotificationRelativeTime,
  getNotificationTypeLabel,
  sanitizeNotificationLink,
} from './notificationHelpers'

export function NotificationsPage() {
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()

  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const mockNotifications = useSelector((s: RootState) => s.kancrew.notifications)
  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  const [tab, setTab] = useState<'ALL' | 'UNREAD'>('ALL')
  const [page, setPage] = useState(0)
  const [reloadTick, setReloadTick] = useState(0)

  const [liveItems, setLiveItems] = useState<AppNotification[]>([])
  const [unreadCount, setUnreadCount] = useState(0)
  const [totalPages, setTotalPages] = useState(0)
  const [hasNext, setHasNext] = useState(false)
  const [hasPrevious, setHasPrevious] = useState(false)
  const [loadedKey, setLoadedKey] = useState<string | null>(null)

  const currentKey = `${tab}:${page}:${reloadTick}`
  const loading = useLiveApi && loadedKey !== currentKey

  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    fetchNotificationsApi({
      unreadOnly: tab === 'UNREAD' ? true : undefined,
      page,
      size: 15,
    })
      .then((feed) => {
        if (!active) return
        setLiveItems(feed.notifications.content)
        setUnreadCount(feed.unreadCount)
        setTotalPages(feed.notifications.totalPages)
        setHasNext(feed.notifications.hasNext)
        setHasPrevious(feed.notifications.hasPrevious)
        setLoadedKey(currentKey)
      })
      .catch((err) => {
        if (!active) return
        toast.error(extractApiError(err).message || 'Không thể tải danh sách thông báo.')
        setLoadedKey(currentKey)
      })
    return () => {
      active = false
    }
  }, [useLiveApi, tab, page, reloadTick, currentKey, toast])

  const displayedItems = useLiveApi
    ? liveItems
    : mockNotifications.filter((n) => (tab === 'UNREAD' ? !n.isRead : true))

  const effectiveUnreadCount = useLiveApi
    ? unreadCount
    : mockNotifications.filter((n) => !n.isRead).length

  const handleMarkRead = async (n: AppNotification, navigateToLink: boolean) => {
    if (!n.isRead) {
      if (useLiveApi) {
        try {
          await markNotificationReadApi(n.id)
          setLiveItems((prev) => prev.map((item) => (item.id === n.id ? { ...item, isRead: true } : item)))
          setUnreadCount((c) => Math.max(0, c - 1))
        } catch (err) {
          toast.error(extractApiError(err).message || 'Không thể đánh dấu đã đọc.')
        }
      } else {
        dispatch(markNotificationRead(n.id))
      }
    }
    if (navigateToLink) {
      navigate(sanitizeNotificationLink(n.link))
    }
  }

  const handleMarkAllRead = async () => {
    if (useLiveApi) {
      try {
        await markAllNotificationsReadApi()
        toast.success('Đã đánh dấu tất cả thông báo là đã đọc.')
        setReloadTick((t) => t + 1)
      } catch (err) {
        toast.error(extractApiError(err).message || 'Không thể đánh dấu tất cả đã đọc.')
      }
    } else {
      dispatch(markAllNotificationsRead())
    }
  }

  return (
    <div className="max-w-4xl mx-auto p-5 sm:p-7 space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-xl font-bold text-[#2C1E16] flex items-center gap-2">
            <Bell className="w-5 h-5 text-[#D97706]" aria-hidden="true" />
            Trung tâm Thông báo
          </h1>
          <p className="text-xs text-[#6B5848] mt-0.5">
            Theo dõi @mention, task quá hạn, task Blocked và lời mời tham gia dự án
          </p>
        </div>

        <WoodyButton
          type="button"
          size="sm"
          variant="secondary"
          disabled={effectiveUnreadCount === 0}
          onClick={() => void handleMarkAllRead()}
        >
          <CheckCheck className="w-4 h-4" aria-hidden="true" />
          Đánh dấu tất cả đã đọc ({effectiveUnreadCount})
        </WoodyButton>
      </div>

      {/* Filter Tabs */}
      <div className="flex items-center gap-2">
        {(
          [
            { key: 'ALL' as const, label: 'Tất cả thông báo' },
            { key: 'UNREAD' as const, label: `Chưa đọc (${effectiveUnreadCount})` },
          ]
        ).map((item) => {
          const active = tab === item.key
          return (
            <button
              key={item.key}
              type="button"
              onClick={() => {
                setTab(item.key)
                setPage(0)
              }}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold border cursor-pointer transition-colors ${
                active
                  ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                  : 'bg-[#FFFDF8] text-[#2C1E16] border-[#CBB697] hover:bg-[#EFE6D5]'
              }`}
            >
              {item.label}
            </button>
          )
        })}
      </div>

      {/* Notification List */}
      <div className="rounded-2xl bg-[#FFFDF8] border border-[#CBB697] shadow-sm overflow-hidden">
        {loading ? (
          <div className="p-5">
            <TaskListSkeleton rows={5} />
          </div>
        ) : displayedItems.length === 0 ? (
          <div className="p-8">
            <EmptyState
              icon={Bell}
              title={tab === 'UNREAD' ? 'Không còn thông báo chưa đọc' : 'Chưa có thông báo nào'}
              description="Khi có thành viên @mention bạn trong comment, gắn cờ Blocked hoặc mời vào project, thông báo sẽ xuất hiện tại đây."
            />
          </div>
        ) : (
          <ul className="divide-y divide-[#E6DAC6]">
            {displayedItems.map((n) => (
              <li
                key={n.id}
                className={`p-4 flex items-start justify-between gap-3 transition-colors ${
                  !n.isRead ? 'bg-[#FEF3C7]/40' : 'bg-[#FFFDF8]'
                }`}
              >
                <button
                  type="button"
                  onClick={() => void handleMarkRead(n, true)}
                  className="flex-1 text-left cursor-pointer group"
                >
                  <div className="flex flex-wrap items-center gap-2">
                    {!n.isRead && (
                      <span className="w-2 h-2 rounded-full bg-[#D97706] shrink-0" aria-label="Chưa đọc" />
                    )}
                    <span className="px-2 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697] text-[10px] font-bold text-[#5D4037]">
                      {getNotificationTypeLabel(n.type)}
                    </span>
                    <span className="text-sm font-bold text-[#2C1E16] group-hover:text-[#D97706] transition-colors">
                      {n.title}
                    </span>
                    <span className="text-[11px] text-[#9A8674]">
                      {formatNotificationRelativeTime(n.createdAt)}
                    </span>
                  </div>
                  <p className="text-xs text-[#6B5848] mt-1">{n.body}</p>
                </button>

                <div className="flex items-center gap-1.5 shrink-0">
                  {!n.isRead && (
                    <button
                      type="button"
                      onClick={() => void handleMarkRead(n, false)}
                      title="Đánh dấu đã đọc"
                      aria-label="Đánh dấu thông báo này đã đọc"
                      className="p-1.5 rounded-lg bg-[#EFE6D5] hover:bg-[#DFD0B8] border border-[#CBB697] text-[#3F6212] cursor-pointer"
                    >
                      <Check className="w-3.5 h-3.5" aria-hidden="true" />
                    </button>
                  )}
                  <button
                    type="button"
                    onClick={() => void handleMarkRead(n, true)}
                    title="Đi tới liên kết"
                    aria-label="Mở liên kết thông báo"
                    className="p-1.5 rounded-lg bg-[#FFFDF8] hover:bg-[#FAF5EB] border border-[#CBB697] text-[#5D4037] cursor-pointer"
                  >
                    <ExternalLink className="w-3.5 h-3.5" aria-hidden="true" />
                  </button>
                </div>
              </li>
            ))}
          </ul>
        )}
      </div>

      {useLiveApi && totalPages > 1 && (
        <div className="flex items-center justify-between text-xs text-[#6B5848]">
          <span>
            Trang <strong className="font-mono-code">{page + 1}</strong> / {totalPages}
          </span>
          <div className="flex items-center gap-2">
            <WoodyButton
              type="button"
              size="sm"
              variant="secondary"
              disabled={!hasPrevious}
              onClick={() => setPage((p) => Math.max(0, p - 1))}
            >
              <ChevronLeft className="w-3.5 h-3.5" aria-hidden="true" />
              Trước
            </WoodyButton>
            <WoodyButton
              type="button"
              size="sm"
              variant="secondary"
              disabled={!hasNext}
              onClick={() => setPage((p) => p + 1)}
            >
              Sau
              <ChevronRight className="w-3.5 h-3.5" aria-hidden="true" />
            </WoodyButton>
          </div>
        </div>
      )}
    </div>
  )
}
