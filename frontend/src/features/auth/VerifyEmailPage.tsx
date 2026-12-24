import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import { AlertTriangle, CheckCircle2, Loader2 } from 'lucide-react'
import { extractApiError } from '../../lib/apiError'
import { verifyEmailApi } from './authApi'
import { AuthSplitLayout } from './AuthSplitLayout'

export function VerifyEmailPage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token')?.trim() ?? ''

  const [resolvedToken, setResolvedToken] = useState<string | null>(null)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)

  const loading = Boolean(token) && resolvedToken !== token

  useEffect(() => {
    if (!token) return
    let active = true
    verifyEmailApi(token)
      .then(() => {
        if (!active) return
        setErrorMessage(null)
        setResolvedToken(token)
      })
      .catch((err) => {
        if (!active) return
        setErrorMessage(
          extractApiError(err).message || 'Mã xác thực email không hợp lệ hoặc đã hết hạn.',
        )
        setResolvedToken(token)
      })
    return () => {
      active = false
    }
  }, [token])

  if (!token || (!loading && errorMessage)) {
    return (
      <AuthSplitLayout
        title="Xác thực email không thành công"
        subtitle="Liên kết xác thực không hợp lệ hoặc đã quá thời hạn 24 giờ"
      >
        <div className="space-y-4">
          <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] flex items-start gap-3">
            <AlertTriangle className="w-5 h-5 text-[#B91C1C] shrink-0 mt-0.5" aria-hidden="true" />
            <p className="text-xs text-[#2C1E16] leading-relaxed">
              {!token
                ? 'Thiếu mã xác thực trong liên kết. Vui lòng mở lại liên kết từ hộp thư của bạn.'
                : errorMessage}
            </p>
          </div>
          <Link
            to="/login"
            className="inline-flex w-full justify-center py-2.5 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-semibold transition-colors"
          >
            Về trang Đăng nhập
          </Link>
        </div>
      </AuthSplitLayout>
    )
  }

  return (
    <AuthSplitLayout
      title={loading ? 'Đang xác thực email...' : 'Xác thực email thành công'}
      subtitle="Hoàn tất xác minh địa chỉ email tài khoản Kancrew"
    >
      {loading ? (
        <div className="py-6 flex flex-col items-center justify-center gap-3 text-[#6B5848]">
          <Loader2 className="w-7 h-7 animate-spin text-[#D97706]" aria-hidden="true" />
          <p className="text-xs">Đang kiểm tra mã xác thực của bạn...</p>
        </div>
      ) : (
        <div className="space-y-5">
          <div className="p-4 rounded-xl bg-[#ECFCCB]/60 border border-[#84CC16]/50 flex items-start gap-3">
            <CheckCircle2 className="w-5 h-5 text-[#3F6212] shrink-0 mt-0.5" aria-hidden="true" />
            <div>
              <p className="text-sm font-semibold text-[#2C1E16]">Email của bạn đã được xác nhận</p>
              <p className="text-xs text-[#6B5848] mt-1">
                Tài khoản Kancrew đã sẵn sàng nhận thông báo dự án và báo cáo tuần.
              </p>
            </div>
          </div>
          <Link
            to="/workspace"
            className="inline-flex w-full justify-center py-2.5 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-semibold transition-colors"
          >
            Vào Workspace
          </Link>
        </div>
      )}
    </AuthSplitLayout>
  )
}
