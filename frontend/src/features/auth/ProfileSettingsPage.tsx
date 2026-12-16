import React, { useState } from 'react'
import { CheckCircle2, KeyRound, Laptop, LogOut, ShieldCheck, Smartphone, UserCog } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import { useNavigate } from 'react-router-dom'
import type { RootState } from '../../store'
import { logout } from '../../store/authSlice'
import { Avatar, RoleBadge, WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { AuthSubmitButton, PasswordInput, PasswordStrengthMeter } from './AuthFormControls'
import { parseSessionDeviceLabel } from './passwordStrength'
import { validateConfirmPassword, validateFullName, validatePassword } from './authValidation'

interface ActiveSessionItem {
  id: string
  userAgent: string
  ipAddress: string
  lastUsedAt: string
  current: boolean
}

const INITIAL_SESSIONS: ActiveSessionItem[] = [
  {
    id: 'sess-current',
    userAgent: typeof navigator !== 'undefined' ? navigator.userAgent : 'Chrome/131 Windows',
    ipAddress: '127.0.0.1',
    lastUsedAt: 'Đang hoạt động',
    current: true,
  },
  {
    id: 'sess-mobile',
    userAgent: 'Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit Safari/604.1',
    ipAddress: '14.161.22.18',
    lastUsedAt: '2 giờ trước',
    current: false,
  },
]

export function ProfileSettingsPage() {
  const dispatch = useDispatch()
  const navigate = useNavigate()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)

  const [fullName, setFullName] = useState(user?.fullName ?? '')
  const [fullNameError, setFullNameError] = useState<string | undefined>()
  const [savingProfile, setSavingProfile] = useState(false)

  const [currentPassword, setCurrentPassword] = useState('')
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [pwSubmitted, setPwSubmitted] = useState(false)
  const [savingPassword, setSavingPassword] = useState(false)

  const [sessions, setSessions] = useState<ActiveSessionItem[]>(INITIAL_SESSIONS)
  const [logoutAllConfirmOpen, setLogoutAllConfirmOpen] = useState(false)

  const newPwCheck = validatePassword(newPassword)
  const confirmPwCheck = validateConfirmPassword(newPassword, confirmPassword)
  const newPwError = (newPassword.length > 0 || pwSubmitted) ? newPwCheck.error : undefined
  const confirmPwError = (confirmPassword.length > 0 || pwSubmitted) ? confirmPwCheck.error : undefined
  const otherSessionCount = sessions.filter((s) => !s.current).length

  const handleSaveProfile = (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateFullName(fullName)
    if (!check.valid) {
      setFullNameError(check.error)
      return
    }
    setFullNameError(undefined)
    setFullName(check.normalized)
    setSavingProfile(true)
    window.setTimeout(() => {
      setSavingProfile(false)
      toast.success('Đã cập nhật hồ sơ', 'Thông tin hiển thị của bạn đã được lưu.')
    }, 250)
  }

  const handleChangePassword = (e: React.FormEvent) => {
    e.preventDefault()
    setPwSubmitted(true)
    if (!currentPassword || !newPwCheck.valid || !confirmPwCheck.valid) return
    setSavingPassword(true)
    window.setTimeout(() => {
      setSavingPassword(false)
      setPwSubmitted(false)
      setCurrentPassword('')
      setNewPassword('')
      setConfirmPassword('')
      toast.success('Đổi mật khẩu thành công', 'Mật khẩu mới đã có hiệu lực.')
    }, 250)
  }

  const handleRevokeSession = (sessionId: string) => {
    setSessions((prev) => prev.filter((s) => s.id !== sessionId))
    toast.info('Đã thu hồi phiên đăng nhập', 'Thiết bị đó sẽ phải đăng nhập lại.')
  }

  const handleLogoutOtherDevices = () => {
    setSessions((prev) => prev.filter((s) => s.current))
    setLogoutAllConfirmOpen(false)
    toast.success('Đã đăng xuất các thiết bị khác')
  }

  return (
    <div className="p-4 sm:p-6 max-w-4xl mx-auto space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div className="flex items-center gap-3.5">
          <Avatar name={user?.fullName ?? 'Kancrew User'} username={user?.username} size="lg" />
          <div>
            <div className="flex flex-wrap items-center gap-2">
              <h1 className="text-xl sm:text-2xl font-bold text-[#2C1E16]">
                Tài khoản &amp; Phiên đăng nhập
              </h1>
              {user && <RoleBadge role={user.systemRole} />}
            </div>
            <p className="text-xs sm:text-sm text-[#6B5848] mt-0.5 font-mono-code">
              @{user?.username ?? 'guest'} · {user?.email ?? ''}
            </p>
          </div>
        </div>

        <WoodyButton
          variant="secondary"
          size="sm"
          onClick={() => {
            dispatch(logout())
            navigate('/login')
          }}
        >
          <LogOut className="w-4 h-4" aria-hidden={true} />
          Đăng xuất
        </WoodyButton>
      </div>

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-5">
        {/* Profile Details */}
        <section className="wood-panel rounded-xl p-5 space-y-4">
          <div className="flex items-center gap-2 border-b border-[#E6DAC6] pb-3">
            <UserCog className="w-4 h-4 text-[#D97706]" aria-hidden={true} />
            <h2 className="text-base font-bold text-[#2C1E16]">Thông tin cá nhân</h2>
          </div>

          <form onSubmit={handleSaveProfile} className="space-y-3.5">
            <div>
              <label htmlFor="prof-username" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                @username
              </label>
              <input
                id="prof-username"
                type="text"
                readOnly
                value={`@${user?.username ?? ''}`}
                className="w-full px-3 py-2 rounded-lg bg-[#EFE6D5]/60 border border-[#CBB697] text-sm font-mono-code text-[#6B5848]"
              />
            </div>

            <div>
              <label htmlFor="prof-email" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Email
              </label>
              <div className="flex items-center gap-2">
                <input
                  id="prof-email"
                  type="email"
                  readOnly
                  value={user?.email ?? ''}
                  className="flex-1 px-3 py-2 rounded-lg bg-[#EFE6D5]/60 border border-[#CBB697] text-sm text-[#6B5848]"
                />
                <span className="inline-flex items-center gap-1 px-2 py-1 rounded-md bg-[#ECFCCB] text-[#3F6212] text-[11px] font-semibold border border-[#84CC16]/40 shrink-0">
                  <CheckCircle2 className="w-3.5 h-3.5" aria-hidden={true} />
                  Đã xác minh
                </span>
              </div>
            </div>

            <div>
              <label htmlFor="prof-fullname" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Họ và tên hiển thị
              </label>
              <input
                id="prof-fullname"
                type="text"
                required
                aria-invalid={Boolean(fullNameError)}
                aria-describedby={fullNameError ? 'prof-fullname-err' : undefined}
                value={fullName}
                onChange={(e) => {
                  setFullName(e.target.value)
                  if (fullNameError) setFullNameError(undefined)
                }}
                className={`w-full px-3 py-2 rounded-lg bg-[#FFFDF8] border text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                  fullNameError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                }`}
              />
              {fullNameError && (
                <p id="prof-fullname-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {fullNameError}
                </p>
              )}
            </div>

            <AuthSubmitButton
              loading={savingProfile}
              idleLabel="Lưu thay đổi hồ sơ"
              loadingLabel="Đang lưu..."
            />
          </form>
        </section>

        {/* Change Password */}
        <section className="wood-panel rounded-xl p-5 space-y-4">
          <div className="flex items-center gap-2 border-b border-[#E6DAC6] pb-3">
            <KeyRound className="w-4 h-4 text-[#D97706]" aria-hidden={true} />
            <h2 className="text-base font-bold text-[#2C1E16]">Đổi mật khẩu</h2>
          </div>

          <form onSubmit={handleChangePassword} noValidate className="space-y-3.5">
            <div>
              <label htmlFor="cp-current" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Mật khẩu hiện tại
              </label>
              <PasswordInput
                id="cp-current"
                value={currentPassword}
                onChange={setCurrentPassword}
                autoComplete="current-password"
                invalid={pwSubmitted && !currentPassword}
              />
            </div>

            <div>
              <label htmlFor="cp-new" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Mật khẩu mới
              </label>
              <PasswordInput
                id="cp-new"
                value={newPassword}
                onChange={setNewPassword}
                minLength={8}
                autoComplete="new-password"
                describedBy={newPwError ? 'cp-new-err cp-strength' : 'cp-strength'}
                invalid={Boolean(newPwError)}
              />
              <PasswordStrengthMeter id="cp-strength" password={newPassword} />
              {newPwError && (
                <p id="cp-new-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {newPwError}
                </p>
              )}
            </div>

            <div>
              <label htmlFor="cp-confirm" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Xác nhận mật khẩu mới
              </label>
              <PasswordInput
                id="cp-confirm"
                value={confirmPassword}
                onChange={setConfirmPassword}
                minLength={8}
                autoComplete="new-password"
                describedBy={confirmPwError ? 'cp-confirm-err' : undefined}
                invalid={Boolean(confirmPwError)}
              />
              {confirmPwError && (
                <p id="cp-confirm-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {confirmPwError}
                </p>
              )}
            </div>

            <AuthSubmitButton
              loading={savingPassword}
              idleLabel="Cập nhật mật khẩu"
              loadingLabel="Đang cập nhật..."
            />
          </form>
        </section>
      </div>

      {/* Active Sessions */}
      <section className="wood-panel rounded-xl p-5 space-y-4">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3 border-b border-[#E6DAC6] pb-3">
          <div className="flex items-center gap-2">
            <ShieldCheck className="w-4 h-4 text-[#3F6212]" aria-hidden={true} />
            <div>
              <h2 className="text-base font-bold text-[#2C1E16]">Phiên đăng nhập đang hoạt động</h2>
              <p className="text-xs text-[#6B5848]">
                Refresh token được bảo vệ trong HttpOnly Cookie và kiểm tra tái sử dụng theo Token Family.
              </p>
            </div>
          </div>

          {otherSessionCount > 0 && (
            <WoodyButton
              variant="danger"
              size="sm"
              onClick={() => setLogoutAllConfirmOpen(true)}
            >
              Đăng xuất khỏi {otherSessionCount} thiết bị khác
            </WoodyButton>
          )}
        </div>

        <div className="divide-y divide-[#E6DAC6]">
          {sessions.map((session) => {
            const label = parseSessionDeviceLabel(session.userAgent)
            const isMobile = label.includes('iPhone') || label.includes('Android')
            const DeviceIcon = isMobile ? Smartphone : Laptop
            return (
              <div
                key={session.id}
                className="py-3 flex flex-col sm:flex-row sm:items-center justify-between gap-3"
              >
                <div className="flex items-start gap-3">
                  <div className="w-9 h-9 rounded-lg bg-[#EFE6D5] border border-[#CBB697] flex items-center justify-center text-[#5D4037] shrink-0">
                    <DeviceIcon className="w-4 h-4" aria-hidden={true} />
                  </div>
                  <div>
                    <div className="flex flex-wrap items-center gap-2">
                      <span className="text-sm font-semibold text-[#2C1E16]">{label}</span>
                      {session.current && (
                        <span className="px-2 py-0.5 rounded-md text-[11px] font-semibold bg-[#ECFCCB] text-[#3F6212] border border-[#84CC16]/40">
                          Thiết bị hiện tại
                        </span>
                      )}
                    </div>
                    <p className="text-xs text-[#6B5848] font-mono-code mt-0.5">
                      IP: {session.ipAddress} · {session.lastUsedAt}
                    </p>
                  </div>
                </div>

                {!session.current && (
                  <WoodyButton
                    variant="secondary"
                    size="sm"
                    onClick={() => handleRevokeSession(session.id)}
                  >
                    Thu hồi phiên
                  </WoodyButton>
                )}
              </div>
            )
          })}
        </div>
      </section>

      <WoodyModal
        open={logoutAllConfirmOpen}
        onClose={() => setLogoutAllConfirmOpen(false)}
        title="Đăng xuất khỏi tất cả thiết bị khác?"
        subtitle="Mọi Refresh Token trên các trình duyệt và thiết bị khác sẽ bị thu hồi ngay lập tức."
        maxWidth="max-w-md"
      >
        <div className="space-y-4">
          <p className="text-sm text-[#2C1E16]">
            Phiên làm việc hiện tại trên thiết bị này vẫn được giữ nguyên.
          </p>
          <div className="flex justify-end gap-2">
            <WoodyButton variant="secondary" onClick={() => setLogoutAllConfirmOpen(false)}>
              Hủy
            </WoodyButton>
            <WoodyButton variant="danger" onClick={handleLogoutOtherDevices}>
              Xác nhận thu hồi
            </WoodyButton>
          </div>
        </div>
      </WoodyModal>
    </div>
  )
}
