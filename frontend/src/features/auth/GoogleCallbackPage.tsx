import React, { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { AlertOctagon, AtSign, Loader2 } from 'lucide-react'
import { useToast } from '../../components/ui/toastContext'
import { AuthSplitLayout } from './AuthSplitLayout'
import { AuthSubmitButton } from './AuthFormControls'
import { normalizeUsername, validateUsername } from './authValidation'

export function GoogleCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const toast = useToast()

  const oauthError = searchParams.get('error')
  const code = searchParams.get('code')
  const isDemo = import.meta.env.DEV && searchParams.get('demo') === '1'
  const needsOnboardingParam = searchParams.get('onboarding') === '1'

  const [status, setStatus] = useState<'verifying' | 'onboarding' | 'error'>(() => {
    if (oauthError) return 'error'
    if (needsOnboardingParam) return 'onboarding'
    if (!code && !isDemo) return 'error'
    return 'verifying'
  })
  const [username, setUsername] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const usernameCheck = validateUsername(username)
  const usernameError = (username.length > 0 || submitted) ? usernameCheck.error : undefined

  useEffect(() => {
    if (status !== 'verifying') return
    const timer = window.setTimeout(() => {
      if (isDemo && !needsOnboardingParam) {
        toast.success('Đã xác thực Google OAuth')
        navigate('/workspace', { replace: true })
      } else if (code) {
        setStatus('onboarding')
      }
    }, 350)
    return () => window.clearTimeout(timer)
  }, [status, isDemo, needsOnboardingParam, code, navigate, toast])

  const handleCompleteOnboarding = (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitted(true)
    if (!usernameCheck.valid) return
    setSubmitting(true)
    window.setTimeout(() => {
      setSubmitting(false)
      toast.success('Hoàn tất thiết lập @username', `Tài khoản @${usernameCheck.normalized} đã sẵn sàng.`)
      navigate('/workspace', { replace: true })
    }, 250)
  }

  return (
    <AuthSplitLayout
      title={
        status === 'onboarding'
          ? 'Chọn @username của bạn'
          : status === 'error'
            ? 'Xác thực Google không thành công'
            : 'Đang xác thực với Google...'
      }
      subtitle={
        status === 'onboarding'
          ? 'Hoàn tất bước cuối để dùng @mention và nhận lời mời dự án'
          : 'Kết nối tài khoản Google an toàn qua máy chủ Kancrew'
      }
    >
      {status === 'verifying' && (
        <div className="py-8 flex flex-col items-center text-center space-y-3" role="status" aria-live="polite">
          <Loader2 className="w-8 h-8 text-[#D97706] animate-spin" aria-hidden={true} />
          <p className="text-sm font-medium text-[#2C1E16]">Đang kiểm tra mã xác thực từ Google...</p>
          <p className="text-xs text-[#6B5848]">Vui lòng chờ trong giây lát, không đóng cửa sổ này.</p>
        </div>
      )}

      {status === 'onboarding' && (
        <form onSubmit={handleCompleteOnboarding} noValidate className="space-y-4">
          <div>
            <label htmlFor="oauth-username" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
              @username duy nhất
            </label>
            <div className="relative">
              <AtSign
                className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                aria-hidden={true}
              />
              <input
                id="oauth-username"
                type="text"
                required
                value={username}
                aria-invalid={Boolean(usernameError)}
                aria-describedby={usernameError ? 'oauth-username-err' : undefined}
                onChange={(e) => setUsername(e.target.value.toLowerCase())}
                onBlur={() => setUsername((prev) => normalizeUsername(prev))}
                placeholder="dinhthanh"
                className={`w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border text-sm font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                  usernameError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                }`}
              />
            </div>
            {usernameError && (
              <p id="oauth-username-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {usernameError}
              </p>
            )}
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Hoàn tất & Vào Workspace"
            loadingLabel="Đang tạo hồ sơ..."
          />
        </form>
      )}

      {status === 'error' && (
        <div className="space-y-4">
          <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] flex items-start gap-3">
            <AlertOctagon className="w-5 h-5 text-[#B91C1C] shrink-0 mt-0.5" aria-hidden={true} />
            <p className="text-xs text-[#2C1E16] leading-relaxed">
              {oauthError === 'access_denied'
                ? 'Bạn đã hủy cấp quyền đăng nhập Google.'
                : 'Thiếu mã xác thực Google hợp lệ hoặc phiên OAuth đã hết hạn.'}
            </p>
          </div>
          <Link
            to="/login"
            className="inline-flex items-center justify-center px-4 py-2 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-semibold transition-colors"
          >
            Quay lại trang Đăng nhập
          </Link>
        </div>
      )}
    </AuthSplitLayout>
  )
}
