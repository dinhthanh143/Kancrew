import React, { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate } from 'react-router-dom'
import {
  Bell,
  CheckCheck,
  CheckSquare,
  FolderKanban,
  KanbanSquare,
  LogOut,
  Menu,
  ShieldAlert,
  Sparkles,
  UserCog,
  Users,
  X,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { logout, switchDemoUser } from '../../store/authSlice'
import { markAllNotificationsRead, markNotificationRead } from '../../store/kancrewSlice'
import type { AppNotification } from '../../types/kancrew'
import {
  fetchNotificationsApi,
  markAllNotificationsReadApi,
  markNotificationReadApi,
} from '../../features/notifications/notificationApi'
import {
  NOTIFICATION_POLL_INTERVAL_MS,
  formatNotificationRelativeTime,
  getNotificationTypeLabel,
  sanitizeNotificationLink,
} from '../../features/notifications/notificationHelpers'
import { Avatar, RoleBadge } from '../ui/WoodyPrimitives'

export function AppLayout({ children }: { children: React.ReactNode }) {
  const location = useLocation()
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const projects = useSelector((s: RootState) => s.kancrew.projects)
  const demoNotifications = useSelector((s: RootState) => s.kancrew.notifications)
  const globalKillSwitch = useSelector((s: RootState) => s.kancrew.globalAiKillSwitch)
  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')

  const [sidebarOpen, setSidebarOpen] = useState(false)
  const [notifOpen, setNotifOpen] = useState(false)
  const [liveNotifs, setLiveNotifs] = useState<AppNotification[]>([])
  const [liveUnreadCount, setLiveUnreadCount] = useState<number>(0)
  const [notifVersion, setNotifVersion] = useState(0)

  useEffect(() => {
    if (!useLiveApi) return
    let active = true
    const loadFeed = () => {
      if (typeof document !== 'undefined' && document.visibilityState === 'hidden') return
      fetchNotificationsApi({ page: 0, size: 10 })
        .then((feed) => {
          if (!active) return
          setLiveNotifs(feed.notifications.content)
          setLiveUnreadCount(feed.unreadCount)
        })
        .catch(() => {
          // Keep previous snapshot cleanly on transient polling error
        })
    }
    loadFeed()
    const timer = window.setInterval(loadFeed, NOTIFICATION_POLL_INTERVAL_MS)
    return () => {
      active = false
      window.clearInterval(timer)
    }
  }, [useLiveApi, notifVersion])

  useEffect(() => {
    if (!sidebarOpen && !notifOpen) return
    const handleKeyDown = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        setSidebarOpen(false)
        setNotifOpen(false)
      }
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [sidebarOpen, notifOpen])

  const notifications = useLiveApi ? liveNotifs : demoNotifications
  const unreadCount = useLiveApi
    ? liveUnreadCount
    : demoNotifications.filter((n) => !n.isRead).length

  const handleMarkOneRead = (n: AppNotification) => {
    const targetLink = sanitizeNotificationLink(n.link)
    setNotifOpen(false)
    if (useLiveApi) {
      if (!n.isRead) {
        setLiveNotifs((prev) =>
          prev.map((item) => (item.id === n.id ? { ...item, isRead: true } : item)),
        )
        setLiveUnreadCount((c) => Math.max(0, c - 1))
        markNotificationReadApi(n.id)
          .then(() => setNotifVersion((v) => v + 1))
          .catch(() => setNotifVersion((v) => v + 1))
      }
    } else {
      dispatch(markNotificationRead(n.id))
    }
    navigate(targetLink)
  }

  const handleMarkAllRead = () => {
    if (useLiveApi) {
      setLiveNotifs((prev) => prev.map((item) => ({ ...item, isRead: true })))
      setLiveUnreadCount(0)
      markAllNotificationsReadApi()
        .then(() => setNotifVersion((v) => v + 1))
        .catch(() => setNotifVersion((v) => v + 1))
    } else {
      dispatch(markAllNotificationsRead())
    }
  }

  const navItems = [
    { to: '/workspace', label: 'Workspace', icon: FolderKanban },
    { to: '/my-tasks', label: 'My Tasks', icon: CheckSquare },
    { to: '/notifications', label: 'Thông báo', icon: Bell },
    { to: '/contacts', label: 'Danh bạ & Crew', icon: Users },
  ]

  const isActive = (path: string) =>
    location.pathname === path || (path === '/workspace' && location.pathname === '/')

  return (
    <div className="min-h-screen flex flex-col bg-wood-board">
      <a
        href="#main-content"
        className="sr-only focus:not-sr-only focus:fixed focus:top-2 focus:left-2 focus:z-[70] focus:px-3 focus:py-2 focus:rounded-lg focus:bg-[#D97706] focus:text-white focus:text-xs focus:font-semibold focus:shadow-lg"
      >
        Chuyển tới nội dung chính
      </a>
      {/* Walnut Topbar */}
      <header className="wood-topbar h-14 px-3 sm:px-4 flex items-center justify-between gap-2 sm:gap-3 sticky top-0 z-30 shadow-md">
        <div className="flex items-center gap-2.5 sm:gap-3 min-w-0">
          <button
            type="button"
            onClick={() => setSidebarOpen((v) => !v)}
            aria-label={sidebarOpen ? 'Đóng menu điều hướng' : 'Mở menu điều hướng'}
            aria-expanded={sidebarOpen}
            aria-controls="app-sidebar"
            className="lg:hidden p-1.5 rounded-lg hover:bg-white/10 text-[#FDF8F0] cursor-pointer"
          >
            {sidebarOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>

          <Link to="/workspace" className="flex items-center gap-2.5 group">
            <div className="w-8 h-8 rounded-lg bg-[#D97706] flex items-center justify-center shadow-inner">
              <KanbanSquare className="w-5 h-5 text-white" aria-hidden="true" />
            </div>
            <div className="leading-tight">
              <span className="font-bold text-base tracking-tight text-[#FDF8F0]">Kancrew</span>
              {import.meta.env.DEV && (
                <span className="hidden sm:inline-block ml-2 text-[11px] px-1.5 py-0.5 rounded bg-[#5D4037] text-[#FEF3C7] border border-[#CBB697]/30">
                  Dev Mode
                </span>
              )}
            </div>
          </Link>
        </div>

        {/* Right Controls: AI Status, Demo Switcher, Notifications, Profile */}
        <div className="flex items-center gap-2.5">
          {globalKillSwitch && (
            <span className="hidden md:inline-flex items-center gap-1 px-2.5 py-1 rounded-md bg-[#B91C1C] text-white text-xs font-medium">
              <Sparkles className="w-3.5 h-3.5" aria-hidden="true" />
              AI Kill-Switch ON
            </span>
          )}

          {/* Demo Role Switcher — strictly development only */}
          {import.meta.env.DEV && (
            <label className="hidden sm:flex items-center gap-1.5 text-xs bg-[#2A1A17] border border-[#6B5848]/60 rounded-lg px-2 py-1">
              <span className="text-[#DFD0B8]">Demo:</span>
              <select
                aria-label="Chuyển tài khoản demo"
                value={user?.username ?? 'dinhthanh'}
                onChange={(e) => {
                  dispatch(switchDemoUser(e.target.value))
                  if (e.target.value === 'admin') {
                    navigate('/admin')
                  }
                }}
                className="bg-transparent text-[#FEF3C7] font-medium focus:outline-none cursor-pointer"
              >
                <option value="dinhthanh" className="text-[#2C1E16]">
                  @dinhthanh (Owner)
                </option>
                <option value="minhanh" className="text-[#2C1E16]">
                  @minhanh (Member)
                </option>
                <option value="vanquy" className="text-[#2C1E16]">
                  @vanquy (Viewer)
                </option>
                <option value="admin" className="text-[#2C1E16]">
                  @admin (System Admin)
                </option>
              </select>
            </label>
          )}

          {/* Notification Bell */}
          <div className="relative">
            <button
              type="button"
              onClick={() => {
                const next = !notifOpen
                setNotifOpen(next)
                if (next && useLiveApi) setNotifVersion((v) => v + 1)
              }}
              aria-label={`Thông báo (${unreadCount} chưa đọc)`}
              aria-expanded={notifOpen}
              aria-haspopup="true"
              aria-controls="notification-popover"
              className="relative p-2 rounded-lg hover:bg-white/10 text-[#FDF8F0] cursor-pointer"
            >
              <Bell className="w-5 h-5" aria-hidden="true" />
              {unreadCount > 0 && (
                <span className="absolute top-1 right-1 min-w-4 h-4 px-1 rounded-full bg-[#D97706] text-white text-[10px] font-bold flex items-center justify-center">
                  {unreadCount > 99 ? '99+' : unreadCount}
                </span>
              )}
            </button>

            {notifOpen && (
              <div
                id="notification-popover"
                role="region"
                aria-label="Danh sách thông báo"
                className="fixed sm:absolute left-3 right-3 sm:left-auto sm:right-0 top-14 sm:top-auto sm:mt-2 sm:w-96 rounded-xl bg-[#FFFDF8] border border-[#CBB697] shadow-2xl text-[#2C1E16] z-50 overflow-hidden"
              >
                <div className="px-4 py-2.5 bg-[#EFE6D5] border-b border-[#CBB697] flex items-center justify-between">
                  <span className="text-sm font-bold">
                    Thông báo{unreadCount > 0 ? ` (${unreadCount})` : ''}
                  </span>
                  {unreadCount > 0 && (
                    <button
                      type="button"
                      onClick={handleMarkAllRead}
                      className="text-xs text-[#B45309] hover:underline inline-flex items-center gap-1 cursor-pointer"
                    >
                      <CheckCheck className="w-3.5 h-3.5" aria-hidden="true" />
                      Đánh dấu đã đọc
                    </button>
                  )}
                </div>
                <div className="max-h-80 overflow-y-auto divide-y divide-[#E6DAC6]">
                  {notifications.length === 0 ? (
                    <div className="px-4 py-6 text-center text-xs text-[#6B5848]">
                      Bạn chưa có thông báo mới nào.
                    </div>
                  ) : (
                    notifications.slice(0, 8).map((n) => (
                      <button
                        key={n.id}
                        type="button"
                        onClick={() => handleMarkOneRead(n)}
                        className={`w-full text-left px-4 py-3 hover:bg-[#FAF5EB] transition-colors cursor-pointer ${
                          !n.isRead ? 'bg-[#FEF3C7]/45' : ''
                        }`}
                      >
                        <div className="flex items-center justify-between gap-2">
                          <div className="flex items-center gap-1.5 min-w-0">
                            <span className="text-[10px] font-semibold px-1.5 py-0.5 rounded bg-[#EFE6D5] text-[#6B4F37] shrink-0">
                              {getNotificationTypeLabel(n.type)}
                            </span>
                            <span className="text-xs font-semibold text-[#2C1E16] truncate">
                              {n.title}
                            </span>
                          </div>
                          {!n.isRead && <span className="w-2 h-2 rounded-full bg-[#D97706] shrink-0" />}
                        </div>
                        <p className="text-xs text-[#6B5848] mt-1 line-clamp-2">{n.body}</p>
                        {n.createdAt && (
                          <span className="block text-[10px] text-[#8C7560] mt-1">
                            {formatNotificationRelativeTime(n.createdAt)}
                          </span>
                        )}
                      </button>
                    ))
                  )}
                </div>
                <div className="px-4 py-2 bg-[#FAF5EB] border-t border-[#E6DAC6] text-center">
                  <Link
                    to="/notifications"
                    onClick={() => setNotifOpen(false)}
                    className="text-xs font-semibold text-[#B45309] hover:underline"
                  >
                    Xem tất cả thông báo →
                  </Link>
                </div>
              </div>
            )}
          </div>

          {/* Current User */}
          {user && (
            <div className="flex items-center gap-2 pl-2 border-l border-[#6B5848]/50">
              <Link
                to="/profile"
                aria-label="Mở cài đặt tài khoản và phiên đăng nhập"
                className="flex items-center gap-2 rounded-lg px-1.5 py-1 hover:bg-white/10 transition-colors"
              >
                <Avatar name={user.fullName} username={user.username} size="sm" />
                <div className="hidden md:block leading-tight text-left">
                  <p className="text-xs font-semibold text-[#FDF8F0]">{user.fullName}</p>
                  <p className="text-[11px] text-[#DFD0B8] font-mono-code">@{user.username}</p>
                </div>
              </Link>
              <button
                type="button"
                title="Đăng xuất"
                aria-label="Đăng xuất"
                onClick={() => {
                  dispatch(logout())
                  navigate('/login')
                }}
                className="p-1.5 rounded-lg hover:bg-white/10 text-[#DFD0B8] hover:text-white cursor-pointer"
              >
                <LogOut className="w-4 h-4" />
              </button>
            </div>
          )}
        </div>
      </header>

      <div className="flex-1 flex min-h-0 relative">
        {sidebarOpen && (
          <div
            aria-hidden="true"
            onClick={() => setSidebarOpen(false)}
            className="lg:hidden fixed inset-0 top-14 bg-[#2C1E16]/40 z-10"
          />
        )}
        {/* Sidebar */}
        <aside
          id="app-sidebar"
          aria-label="Thanh bên điều hướng"
          className={`wood-sidebar w-64 shrink-0 flex flex-col justify-between p-4 z-20 transition-transform lg:translate-x-0 ${
            sidebarOpen ? 'fixed inset-y-14 left-0 translate-x-0 shadow-2xl overflow-y-auto' : 'hidden lg:flex'
          }`}
        >
          <div className="space-y-6">
            <nav className="space-y-1" aria-label="Điều hướng chính">
              {navItems.map((item) => {
                const Icon = item.icon
                const active = isActive(item.to)
                return (
                  <Link
                    key={item.to}
                    to={item.to}
                    onClick={() => setSidebarOpen(false)}
                    className={`flex items-center gap-2.5 px-3 py-2 rounded-lg text-sm font-medium transition-colors ${
                      active
                        ? 'bg-[#3E2723] text-[#FDF8F0] shadow-sm'
                        : 'text-[#2C1E16] hover:bg-[#CBB697]/45'
                    }`}
                  >
                    <Icon className="w-4 h-4 shrink-0" aria-hidden="true" />
                    <span>{item.label}</span>
                  </Link>
                )
              })}

              {user?.systemRole === 'SYSTEM_ADMIN' && (
                <Link
                  to="/admin"
                  onClick={() => setSidebarOpen(false)}
                  className={`flex items-center gap-2.5 px-3 py-2 rounded-lg text-sm font-medium transition-colors ${
                    location.pathname.startsWith('/admin')
                      ? 'bg-[#3E2723] text-[#FDF8F0] shadow-sm'
                      : 'text-[#92400E] bg-[#FEF3C7]/70 hover:bg-[#FEF3C7]'
                  }`}
                >
                  <ShieldAlert className="w-4 h-4 shrink-0" aria-hidden="true" />
                  <span>System Admin</span>
                </Link>
              )}
            </nav>

            {/* Quick Boards */}
            <div>
              <p className="px-3 text-[11px] font-bold uppercase tracking-wider text-[#6B5848] mb-2">
                Bảng Kanban gần đây
              </p>
              <div className="space-y-1">
                {projects.map((p) => {
                  const boardPath = `/projects/${p.id}/board`
                  const active = location.pathname.startsWith(`/projects/${p.id}`)
                  return (
                    <Link
                      key={p.id}
                      to={boardPath}
                      onClick={() => setSidebarOpen(false)}
                      className={`flex items-center justify-between gap-2 px-3 py-2 rounded-lg text-xs transition-colors ${
                        active
                          ? 'bg-[#FFFDF8] text-[#2C1E16] font-semibold border border-[#CBB697] shadow-xs'
                          : 'text-[#2C1E16] hover:bg-[#CBB697]/40'
                      }`}
                    >
                      <span className="truncate">{p.name}</span>
                      <span className="font-mono-code text-[10px] px-1.5 py-0.5 rounded bg-[#EFE6D5] text-[#6B5848] border border-[#CBB697]">
                        {p.keyPrefix}
                      </span>
                    </Link>
                  )
                })}
              </div>
            </div>
          </div>

          <div className="pt-4 border-t border-[#CBB697] space-y-2">
            <div className="flex items-center justify-between text-xs text-[#6B5848]">
              <span>Vai trò hệ thống</span>
              <RoleBadge role={user?.systemRole ?? 'STANDARD_USER'} />
            </div>
            <Link
              to="/profile"
              onClick={() => setSidebarOpen(false)}
              className={`flex items-center gap-2 px-3 py-2 rounded-lg text-xs font-medium transition-colors ${
                location.pathname === '/profile'
                  ? 'bg-[#3E2723] text-[#FDF8F0]'
                  : 'text-[#2C1E16] hover:bg-[#CBB697]/45'
              }`}
            >
              <UserCog className="w-3.5 h-3.5 shrink-0" aria-hidden={true} />
              <span>Tài khoản &amp; Phiên</span>
            </Link>
            {import.meta.env.DEV && (
              <Link
                to="/login"
                className="block text-center text-xs text-[#6B5848] hover:text-[#2C1E16] underline"
              >
                Xem trang Login / Auth
              </Link>
            )}
          </div>
        </aside>

        {/* Main Content */}
        <main id="main-content" tabIndex={-1} className="flex-1 min-w-0 overflow-x-hidden focus:outline-none">
          {children}
        </main>
      </div>
    </div>
  )
}
