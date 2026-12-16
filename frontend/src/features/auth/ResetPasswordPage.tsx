import React, { useState } from 'react'
import { Link, useNavigate, useSearchParams } from 'react-router-dom'
import { AlertTriangle, CheckCircle2 } from 'lucide-react'
import { useToast } from '../../components/ui/toastContext'
import { AuthSplitLayout } from './AuthSplitLayout'
import { AuthSubmitButton, PasswordInput, PasswordStrengthMeter } from './AuthFormControls'
import { validateConfirmPassword, validatePassword } from './authValidation'

export function ResetPasswordPage() {
  const [searchParams] = useSearchParams()
  const navigate = useNavigate()
  const toast = useToast()

  const token = searchParams.get('token')?.trim() ?? ''
  const [newPassword, setNewPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [completed, setCompleted] = useState(false)

  const pwCheck = validatePassword(newPassword)
  const confirmCheck = validateConfirmPassword(newPassword, confirmPassword)
  const showPwError = (newPassword.length > 0 || submitted) ? pwCheck.error : undefined
  const showConfirmError = (confirmPassword.length > 0 || submitted) ? confirmCheck.error : undefined

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitted(true)
    if (!token || !pwCheck.valid || !confirmCheck.valid) return
    setSubmitting(true)
    window.setTimeout(() => {
      setSubmitting(false)
      setCompleted(true)
      toast.success('Đặt lại mật khẩu thành công', 'Bạn có thể đăng nhập bằng mật khẩu mới.')
    }, 250)
  }

  if (!token) {
    return (
      <AuthSplitLayout
        title="Liên kết không hợp lệ"
        subtitle="Thiếu mã xác thực đặt lại mật khẩu hoặc liên kết đã hết hạn"
      >
        <div className="space-y-4">
          <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] flex items-start gap-3">
            <AlertTriangle className="w-5 h-5 text-[#B91C1C] shrink-0 mt-0.5" aria-hidden={true} />
            <p className="text-xs text-[#2C1E16] leading-relaxed">
              Vui lòng yêu cầu một liên kết khôi phục mật khẩu mới. Mỗi liên kết chỉ sử dụng một lần trong vòng 30 phút.
            </p>
          </div>
          <div className="flex items-center justify-between text-xs">
            <Link
              to="/forgot-password"
              className="px-4 py-2 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white font-semibold transition-colors"
            >
              Yêu cầu liên kết mới
            </Link>
            <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
              Về trang Đăng nhập
            </Link>
          </div>
        </div>
      </AuthSplitLayout>
    )
  }

  return (
    <AuthSplitLayout
      title="Đặt lại mật khẩu mới"
      subtitle="Chọn mật khẩu mạnh tối thiểu 8 ký tự gồm chữ hoa, chữ thường và số"
    >
      {completed ? (
        <div className="space-y-5">
          <div className="p-4 rounded-xl bg-[#ECFCCB]/60 border border-[#84CC16]/50 flex items-start gap-3">
            <CheckCircle2 className="w-5 h-5 text-[#3F6212] shrink-0 mt-0.5" aria-hidden={true} />
            <div>
              <p className="text-sm font-semibold text-[#2C1E16]">Mật khẩu đã được cập nhật</p>
              <p className="text-xs text-[#6B5848] mt-1">
                Các phiên đăng nhập cũ sẽ được yêu cầu xác thực lại để đảm bảo an toàn.
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={() => navigate('/login')}
            className="w-full py-2.5 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-semibold transition-colors cursor-pointer"
          >
            Đăng nhập ngay
          </button>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <div>
            <label htmlFor="reset-pw" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
              Mật khẩu mới
            </label>
            <PasswordInput
              id="reset-pw"
              value={newPassword}
              onChange={setNewPassword}
              minLength={8}
              autoComplete="new-password"
              placeholder="Tối thiểu 8 ký tự (Hoa, thường, số)"
              describedBy={showPwError ? 'reset-pw-err reset-pw-strength' : 'reset-pw-strength'}
              invalid={Boolean(showPwError)}
            />
            <PasswordStrengthMeter id="reset-pw-strength" password={newPassword} />
            {showPwError && (
              <p id="reset-pw-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {showPwError}
              </p>
            )}
          </div>

          <div>
            <label
              htmlFor="reset-pw-confirm"
              className="block text-xs font-semibold text-[#2C1E16] mb-1.5"
            >
              Xác nhận mật khẩu mới
            </label>
            <PasswordInput
              id="reset-pw-confirm"
              value={confirmPassword}
              onChange={setConfirmPassword}
              minLength={8}
              autoComplete="new-password"
              placeholder="Nhập lại mật khẩu mới"
              describedBy={showConfirmError ? 'reset-pw-confirm-error' : undefined}
              invalid={Boolean(showConfirmError)}
            />
            {showConfirmError && (
              <p id="reset-pw-confirm-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {showConfirmError}
              </p>
            )}
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Cập nhật mật khẩu"
            loadingLabel="Đang lưu mật khẩu..."
          />
        </form>
      )}
    </AuthSplitLayout>
  )
}
