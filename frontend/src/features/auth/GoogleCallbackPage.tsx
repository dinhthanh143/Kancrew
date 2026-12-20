import React, { useEffect, useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { AlertOctagon, AtSign, Loader2 } from 'lucide-react'
import { useDispatch } from 'react-redux'
import { setCredentials } from '../../store/authSlice'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import { AuthSplitLayout } from './AuthSplitLayout'
import { AuthSubmitButton } from './AuthFormControls'
import { normalizeUsername, validateUsername } from './authValidation'
import { authenticateWithGoogleCode, completeGoogleOnboarding } from './authApi'

export function GoogleCallbackPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()

  const oauthError = searchParams.get('error')
  const code = searchParams.get('code')
  const isDemo = import.meta.env.DEV && searchParams.get('demo') === '1'
  const needsOnboardingParam = searchParams.get('onboarding') === '1'

  const [status, setStatus] = useState<'verifying' | 'onboarding' | 'error'>(() => {
    if (oauthError) return 'error'
    if (needsOnboardingParam && isDemo) return 'onboarding'
    if (!code && !isDemo) return 'error'
    return 'verifying'
  })
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const [username, setUsername] = useState('')
  const [serverError, setServerError] = useState<string | undefined>()
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const usernameCheck = validateUsername(username)
  const usernameError = serverError ?? ((username.length > 0 || submitted) ? usernameCheck.error : undefined)

  useEffect(() => {
    if (status !== 'verifying') return
    let active = true

    if (isDemo && !code) {
      const timer = window.setTimeout(() => {
        if (!active) return
        toast.success('Đã xác thực Google OAuth')
        navigate('/workspace', { replace: true })
      }, 300)
      return () => {
        active = false
        window.clearTimeout(timer)
      }
    }

    if (code) {
      const redirectUri = `${window.location.origin}/auth/google/callback`
      authenticateWithGoogleCode(code, redirectUri)
        .then((authData) => {
          if (!active) return
          dispatch(
            setCredentials({
              user: {
                id: authData.user.id,
                username: authData.user.username,
                email: authData.user.email,
                fullName: authData.user.fullName,
                avatarUrl: authData.user.avatarUrl,
                systemRole: authData.user.systemRole,
              },
              accessToken: authData.accessToken,
            }),
          )
          if (!authData.user.onboardingCompleted) {
            setStatus('onboarding')
          } else {
            toast.success('Đăng nhập Google thành công')
            navigate('/workspace', { replace: true })
          }
        })
        .catch((err) => {
          if (!active) return
          const parsed = extractApiError(err)
          setErrorMessage(parsed.message)
          setStatus('error')
        })
    }

    return () => {
      active = false
    }
  }, [status, isDemo, code, dispatch, navigate, toast])

  const handleCompleteOnboarding = async (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitted(true)
    setServerError(undefined)
    if (!usernameCheck.valid) return

    setSubmitting(true)
    if (isDemo && !code) {
      window.setTimeout(() => {
        setSubmitting(false)
        toast.success('Hoàn tất thiết lập @username', `Tài khoản @${usernameCheck.normalized} đã sẵn sàng.`)
        navigate('/workspace', { replace: true })
      }, 250)
      return
    }

    try {
      const updated = await completeGoogleOnboarding(usernameCheck.normalized)
      dispatch(
        setCredentials({
          user: {
            id: updated.user.id,
            username: updated.user.username,
            email: updated.user.email,
            fullName: updated.user.fullName,
            avatarUrl: updated.user.avatarUrl,
            systemRole: updated.user.systemRole,
          },
          accessToken: updated.accessToken,
        }),
      )
      toast.success('Hoàn tất thiết lập @username', `Tài khoản @${updated.user.username} đã sẵn sàng.`)
      navigate('/workspace', { replace: true })
    } catch (err) {
      const parsed = extractApiError(err)
      setServerError(parsed.fieldErrorMap.username ?? parsed.message)
    } finally {
      setSubmitting(false)
    }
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
                onChange={(e) => {
                  setUsername(e.target.value.toLowerCase())
                  if (serverError) setServerError(undefined)
                }}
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
              {errorMessage ??
                (oauthError === 'access_denied'
                  ? 'Bạn đã hủy cấp quyền đăng nhập Google.'
                  : 'Thiếu mã xác thực Google hợp lệ hoặc phiên OAuth đã hết hạn.')}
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
