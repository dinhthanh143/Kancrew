import React, { useEffect, useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AtSign, CheckCircle2, Loader2, Mail, User } from 'lucide-react'
import { useToast } from '../../components/ui/toastContext'
import { AuthSplitLayout } from './AuthSplitLayout'
import {
  AuthSubmitButton,
  GoogleContinueButton,
  PasswordInput,
  PasswordStrengthMeter,
} from './AuthFormControls'
import {
  normalizeEmail,
  normalizeUsername,
  validateConfirmPassword,
  validateEmail,
  validateFullName,
  validatePassword,
  validateRegisterForm,
  validateUsername,
} from './authValidation'
import { checkUsernameAvailability } from './authApi'

export function RegisterPage() {
  const navigate = useNavigate()
  const toast = useToast()

  const [username, setUsername] = useState('')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [touched, setTouched] = useState<Record<string, boolean>>({})
  const [submitted, setSubmitted] = useState(false)
  const [serverErrors, setServerErrors] = useState<Record<string, string>>({})
  const [usernameAvailability, setUsernameAvailability] = useState<{
    username: string
    status: 'available' | 'taken' | 'idle'
  } | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [googleLoading, setGoogleLoading] = useState(false)

  const usernameCheck = validateUsername(username)
  const fullNameCheck = validateFullName(fullName)
  const emailCheck = validateEmail(email)
  const passwordCheck = validatePassword(password)
  const confirmCheck = validateConfirmPassword(password, confirmPassword)

  const usernameStatus: 'idle' | 'checking' | 'available' | 'taken' = !usernameCheck.valid
    ? 'idle'
    : usernameAvailability?.username === usernameCheck.normalized
      ? usernameAvailability.status
      : 'checking'

  useEffect(() => {
    if (!usernameCheck.valid) return
    let active = true
    const target = usernameCheck.normalized
    const timer = window.setTimeout(async () => {
      const res = await checkUsernameAvailability(target)
      if (!active) return
      if (!res) {
        setUsernameAvailability({ username: target, status: 'idle' })
        return
      }
      if (res.available) {
        setUsernameAvailability({ username: target, status: 'available' })
        setServerErrors((prev) => {
          const next = { ...prev }
          delete next.username
          return next
        })
      } else {
        setUsernameAvailability({ username: target, status: 'taken' })
        setServerErrors((prev) => ({
          ...prev,
          username:
            res.reason === 'RESERVED_USERNAME'
              ? 'Username chứa từ khóa hệ thống không được phép.'
              : 'Username này đã được sử dụng.',
        }))
      }
    }, 350)
    return () => {
      active = false
      window.clearTimeout(timer)
    }
  }, [usernameCheck.valid, usernameCheck.normalized])

  const showError = (field: string, localError?: string) => {
    if (serverErrors[field]) return serverErrors[field]
    if ((touched[field] || submitted) && localError) return localError
    return undefined
  }

  const usernameError = showError('username', usernameCheck.error)
  const fullNameError = showError('fullName', fullNameCheck.error)
  const emailError = showError('email', emailCheck.error)
  const passwordError = showError('password', passwordCheck.error)
  const confirmError = showError('confirmPassword', confirmCheck.error)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitted(true)
    const validation = validateRegisterForm({
      username,
      fullName,
      email,
      password,
      confirmPassword,
    })
    if (!validation.valid || usernameStatus === 'taken') return

    setSubmitting(true)
    window.setTimeout(() => {
      setSubmitting(false)
      toast.success(
        'Đăng ký thành công',
        `Tài khoản @${normalizeUsername(username)} (${normalizeEmail(email)}) đã sẵn sàng.`,
      )
      navigate('/workspace')
    }, 250)
  }

  const handleGoogleContinue = () => {
    setGoogleLoading(true)
    window.setTimeout(() => {
      setGoogleLoading(false)
      navigate('/auth/google/callback?demo=1&onboarding=1')
    }, 200)
  }

  return (
    <AuthSplitLayout
      title="Tạo tài khoản Kancrew"
      subtitle="Định danh bằng @username duy nhất để @mention và nhận lời mời nhanh"
    >
      <div className="space-y-4">
        <GoogleContinueButton onClick={handleGoogleContinue} loading={googleLoading} />

        <div className="relative flex items-center py-1" aria-hidden="true">
          <div className="flex-grow border-t border-[#E6DAC6]" />
          <span className="shrink mx-3 text-[11px] uppercase tracking-wider text-[#9A8674]">
            hoặc đăng ký bằng email
          </span>
          <div className="flex-grow border-t border-[#E6DAC6]" />
        </div>

        <form onSubmit={handleSubmit} noValidate className="space-y-3.5">
          <div>
            <div className="flex items-center justify-between mb-1">
              <label htmlFor="reg-username" className="block text-xs font-semibold text-[#2C1E16]">
                Username (dùng cho @mention &amp; Invite)
              </label>
              {usernameStatus === 'checking' && (
                <span className="inline-flex items-center gap-1 text-[11px] text-[#6B5848]">
                  <Loader2 className="w-3 h-3 animate-spin" aria-hidden={true} />
                  Đang kiểm tra...
                </span>
              )}
              {usernameStatus === 'available' && !usernameError && (
                <span className="inline-flex items-center gap-1 text-[11px] text-[#3F6212] font-semibold">
                  <CheckCircle2 className="w-3 h-3" aria-hidden={true} />
                  Có thể sử dụng
                </span>
              )}
            </div>
            <div className="relative">
              <AtSign
                className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                aria-hidden={true}
              />
              <input
                id="reg-username"
                type="text"
                required
                autoComplete="username"
                aria-invalid={Boolean(usernameError)}
                aria-describedby={usernameError ? 'reg-username-error' : undefined}
                value={username}
                onChange={(e) => {
                  setUsername(e.target.value.toLowerCase())
                  setServerErrors((prev) => {
                    const next = { ...prev }
                    delete next.username
                    return next
                  })
                }}
                onBlur={() => {
                  setUsername((prev) => normalizeUsername(prev))
                  setTouched((prev) => ({ ...prev, username: true }))
                }}
                placeholder="dinhthanh"
                className={`w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border text-sm font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                  usernameError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                }`}
              />
            </div>
            {usernameError && (
              <p id="reg-username-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {usernameError}
              </p>
            )}
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
            <div>
              <label htmlFor="reg-fullname" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Họ và tên
              </label>
              <div className="relative">
                <User
                  className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                  aria-hidden={true}
                />
                <input
                  id="reg-fullname"
                  type="text"
                  required
                  autoComplete="name"
                  aria-invalid={Boolean(fullNameError)}
                  aria-describedby={fullNameError ? 'reg-fullname-error' : undefined}
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  onBlur={() => setTouched((prev) => ({ ...prev, fullName: true }))}
                  placeholder="Đinh Đình Thành"
                  className={`w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                    fullNameError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                  }`}
                />
              </div>
              {fullNameError && (
                <p id="reg-fullname-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {fullNameError}
                </p>
              )}
            </div>

            <div>
              <label htmlFor="reg-email" className="block text-xs font-semibold text-[#2C1E16] mb-1">
                Email
              </label>
              <div className="relative">
                <Mail
                  className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                  aria-hidden={true}
                />
                <input
                  id="reg-email"
                  type="email"
                  required
                  autoComplete="email"
                  aria-invalid={Boolean(emailError)}
                  aria-describedby={emailError ? 'reg-email-error' : undefined}
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  onBlur={() => {
                    setEmail((prev) => normalizeEmail(prev))
                    setTouched((prev) => ({ ...prev, email: true }))
                  }}
                  placeholder="thanh.dd@kancrew.vn"
                  className={`w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                    emailError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                  }`}
                />
              </div>
              {emailError && (
                <p id="reg-email-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                  {emailError}
                </p>
              )}
            </div>
          </div>

          <div>
            <label htmlFor="reg-pw" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Mật khẩu
            </label>
            <PasswordInput
              id="reg-pw"
              value={password}
              onChange={(val) => {
                setPassword(val)
                setTouched((prev) => ({ ...prev, password: true }))
              }}
              minLength={8}
              autoComplete="new-password"
              placeholder="Tối thiểu 8 ký tự (Hoa, thường, số)"
              describedBy={passwordError ? 'reg-pw-error reg-pw-strength' : 'reg-pw-strength'}
              invalid={Boolean(passwordError)}
            />
            <PasswordStrengthMeter id="reg-pw-strength" password={password} />
            {passwordError && (
              <p id="reg-pw-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {passwordError}
              </p>
            )}
          </div>

          <div>
            <label htmlFor="reg-pw-confirm" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Xác nhận mật khẩu
            </label>
            <PasswordInput
              id="reg-pw-confirm"
              value={confirmPassword}
              onChange={(val) => {
                setConfirmPassword(val)
                setTouched((prev) => ({ ...prev, confirmPassword: true }))
              }}
              minLength={8}
              autoComplete="new-password"
              placeholder="Nhập lại mật khẩu"
              describedBy={confirmError ? 'reg-pw-confirm-error' : undefined}
              invalid={Boolean(confirmError)}
            />
            {confirmError && (
              <p id="reg-pw-confirm-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {confirmError}
              </p>
            )}
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Đăng ký tài khoản"
            loadingLabel="Đang tạo tài khoản..."
            disabled={usernameStatus === 'taken'}
          />
        </form>

        <p className="text-center text-xs text-[#6B5848]">
          Đã có tài khoản?{' '}
          <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
            Đăng nhập
          </Link>
        </p>
      </div>
    </AuthSplitLayout>
  )
}
