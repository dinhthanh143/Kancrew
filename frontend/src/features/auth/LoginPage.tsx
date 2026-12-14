import React, { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { Mail, Sparkles, UserCheck } from 'lucide-react'
import { useDispatch } from 'react-redux'
import { switchDemoUser } from '../../store/authSlice'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { AuthSplitLayout } from './AuthSplitLayout'
import { AuthSubmitButton, GoogleContinueButton, PasswordInput } from './AuthFormControls'

export function LoginPage() {
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()

  const [identifier, setIdentifier] = useState(import.meta.env.DEV ? 'dinhthanh' : '')
  const [password, setPassword] = useState(import.meta.env.DEV ? 'Password123!' : '')
  const [submitting, setSubmitting] = useState(false)
  const [googleLoading, setGoogleLoading] = useState(false)

  const handleLogin = (e: React.FormEvent) => {
    e.preventDefault()
    if (!identifier.trim() || !password) return
    setSubmitting(true)
    const clean = identifier.replace(/^@/, '').trim().toLowerCase()
    const target = ['dinhthanh', 'minhanh', 'vanquy', 'admin'].includes(clean) ? clean : 'dinhthanh'
    window.setTimeout(() => {
      if (import.meta.env.DEV) {
        dispatch(switchDemoUser(target))
      }
      setSubmitting(false)
      toast.success('Đăng nhập thành công')
      navigate(target === 'admin' ? '/admin' : '/workspace')
    }, 250)
  }

  const handleQuickDemo = (username: string) => {
    if (!import.meta.env.DEV) return
    dispatch(switchDemoUser(username))
    navigate(username === 'admin' ? '/admin' : '/workspace')
  }

  const handleGoogleContinue = () => {
    setGoogleLoading(true)
    window.setTimeout(() => {
      setGoogleLoading(false)
      navigate('/auth/google/callback?demo=1')
    }, 200)
  }

  return (
    <AuthSplitLayout
      title="Đăng nhập Kancrew"
      subtitle="Sử dụng email hoặc @username để tiếp tục làm việc trên bảng gỗ"
    >
      <div className="space-y-4">
        <GoogleContinueButton onClick={handleGoogleContinue} loading={googleLoading} />

        <div className="relative flex items-center py-1" aria-hidden="true">
          <div className="flex-grow border-t border-[#E6DAC6]" />
          <span className="shrink mx-3 text-[11px] uppercase tracking-wider text-[#9A8674]">
            hoặc
          </span>
          <div className="flex-grow border-t border-[#E6DAC6]" />
        </div>

        <form onSubmit={handleLogin} className="space-y-4">
          <div>
            <label htmlFor="login-id" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
              Email hoặc @username
            </label>
            <div className="relative">
              <Mail
                className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                aria-hidden={true}
              />
              <input
                id="login-id"
                type="text"
                required
                autoComplete="username"
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                placeholder="@dinhthanh hoặc email@domain.vn"
                className="w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label htmlFor="login-pw" className="block text-xs font-semibold text-[#2C1E16]">
                Mật khẩu
              </label>
              <Link to="/forgot-password" className="text-xs font-medium text-[#B45309] hover:underline">
                Quên mật khẩu?
              </Link>
            </div>
            <PasswordInput
              id="login-pw"
              value={password}
              onChange={setPassword}
              autoComplete="current-password"
            />
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Đăng nhập vào Workspace"
            loadingLabel="Đang xác thực..."
          />
        </form>

        {/* Quick Demo Role Buttons — strictly development only */}
        {import.meta.env.DEV && (
          <div className="pt-4 border-t border-[#E6DAC6]">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-[#6B5848] mb-2 flex items-center gap-1.5">
              <Sparkles className="w-3.5 h-3.5 text-[#D97706]" aria-hidden={true} />
              Truy cập nhanh (Dev Demo Roles)
            </p>
            <div className="grid grid-cols-2 gap-2">
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('dinhthanh')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden={true} />
                Owner (@dinhthanh)
              </WoodyButton>
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('minhanh')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden={true} />
                Member (@minhanh)
              </WoodyButton>
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('vanquy')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden={true} />
                Viewer (@vanquy)
              </WoodyButton>
              <WoodyButton type="button" variant="wood" size="sm" onClick={() => handleQuickDemo('admin')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden={true} />
                System Admin
              </WoodyButton>
            </div>
          </div>
        )}

        <p className="text-center text-xs text-[#6B5848] pt-1">
          Chưa có tài khoản?{' '}
          <Link to="/register" className="font-semibold text-[#B45309] hover:underline">
            Đăng ký ngay
          </Link>
        </p>
      </div>
    </AuthSplitLayout>
  )
}
