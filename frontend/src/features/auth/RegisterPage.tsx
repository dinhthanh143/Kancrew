import React, { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AtSign, Mail, User } from 'lucide-react'
import { useToast } from '../../components/ui/toastContext'
import { AuthSplitLayout } from './AuthSplitLayout'
import {
  AuthSubmitButton,
  GoogleContinueButton,
  PasswordInput,
  PasswordStrengthMeter,
} from './AuthFormControls'
import { evaluatePasswordStrength } from './passwordStrength'

export function RegisterPage() {
  const navigate = useNavigate()
  const toast = useToast()

  const [username, setUsername] = useState('')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [googleLoading, setGoogleLoading] = useState(false)

  const usernameValid = /^[a-z0-9._-]{3,30}$/.test(username)
  const pwStrength = evaluatePasswordStrength(password)
  const confirmMismatch = confirmPassword.length > 0 && confirmPassword !== password

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!usernameValid || !pwStrength.isValidPolicy || confirmPassword !== password) return
    setSubmitting(true)
    window.setTimeout(() => {
      setSubmitting(false)
      toast.success('Đăng ký thành công', 'Chào mừng bạn đến với Kancrew Workspace.')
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

        <form onSubmit={handleSubmit} className="space-y-3.5">
          <div>
            <label htmlFor="reg-username" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Username (dùng cho @mention &amp; Invite)
            </label>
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
                aria-invalid={username.length > 0 && !usernameValid}
                aria-describedby={username.length > 0 && !usernameValid ? 'reg-username-error' : undefined}
                value={username}
                onChange={(e) => setUsername(e.target.value.toLowerCase().trim())}
                placeholder="dinhthanh"
                className="w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
            {username.length > 0 && !usernameValid && (
              <p id="reg-username-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                Chỉ dùng chữ thường a-z, số 0-9, dấu chấm, gạch dưới hoặc gạch ngang (3–30 ký tự).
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
                  value={fullName}
                  onChange={(e) => setFullName(e.target.value)}
                  placeholder="Đinh Đình Thành"
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
                />
              </div>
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
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="thanh.dd@kancrew.vn"
                  className="w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
                />
              </div>
            </div>
          </div>

          <div>
            <label htmlFor="reg-pw" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Mật khẩu
            </label>
            <PasswordInput
              id="reg-pw"
              value={password}
              onChange={setPassword}
              minLength={8}
              autoComplete="new-password"
              placeholder="Tối thiểu 8 ký tự (Hoa, thường, số)"
              describedBy="reg-pw-strength"
              invalid={password.length > 0 && !pwStrength.isValidPolicy}
            />
            <PasswordStrengthMeter id="reg-pw-strength" password={password} />
          </div>

          <div>
            <label htmlFor="reg-pw-confirm" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Xác nhận mật khẩu
            </label>
            <PasswordInput
              id="reg-pw-confirm"
              value={confirmPassword}
              onChange={setConfirmPassword}
              minLength={8}
              autoComplete="new-password"
              placeholder="Nhập lại mật khẩu"
              describedBy={confirmMismatch ? 'reg-pw-confirm-error' : undefined}
              invalid={confirmMismatch}
            />
            {confirmMismatch && (
              <p id="reg-pw-confirm-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                Mật khẩu xác nhận chưa khớp.
              </p>
            )}
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Đăng ký tài khoản"
            loadingLabel="Đang tạo tài khoản..."
            disabled={
              (username.length > 0 && !usernameValid) ||
              (password.length > 0 && !pwStrength.isValidPolicy) ||
              confirmMismatch
            }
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
