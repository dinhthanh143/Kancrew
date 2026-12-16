import React, { useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, Mail } from 'lucide-react'
import { AuthSplitLayout } from './AuthSplitLayout'
import { AuthSubmitButton } from './AuthFormControls'
import { normalizeEmail, validateEmail } from './authValidation'

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [emailError, setEmailError] = useState<string | undefined>()
  const [sent, setSent] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    const check = validateEmail(email)
    if (!check.valid) {
      setEmailError(check.error)
      return
    }
    setEmailError(undefined)
    setEmail(check.normalized)
    setSubmitting(true)
    window.setTimeout(() => {
      setSubmitting(false)
      setSent(true)
    }, 250)
  }

  return (
    <AuthSplitLayout
      title="Khôi phục mật khẩu"
      subtitle="Nhập email đã đăng ký để nhận liên kết đặt lại mật khẩu dùng một lần (hiệu lực 30 phút)"
    >
      {sent ? (
        <div className="space-y-5 py-2">
          <div className="p-4 rounded-xl bg-[#ECFCCB]/60 border border-[#84CC16]/50 flex items-start gap-3">
            <CheckCircle2 className="w-5 h-5 text-[#3F6212] shrink-0 mt-0.5" aria-hidden={true} />
            <div className="space-y-1 text-sm text-[#2C1E16]">
              <p className="font-semibold">Kiểm tra hộp thư của bạn</p>
              <p className="text-xs text-[#6B5848] leading-relaxed">
                Nếu địa chỉ <strong className="text-[#2C1E16]">{normalizeEmail(email)}</strong> tồn
                tại trên hệ thống, chúng tôi đã gửi hướng dẫn đặt lại mật khẩu.
              </p>
            </div>
          </div>

          <div className="flex flex-wrap items-center justify-between gap-3 text-xs">
            <button
              type="button"
              onClick={() => setSent(false)}
              className="text-[#6B5848] hover:text-[#2C1E16] underline cursor-pointer"
            >
              Thử lại với email khác
            </button>
            <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
              Quay lại trang Đăng nhập
            </Link>
          </div>
        </div>
      ) : (
        <form onSubmit={handleSubmit} noValidate className="space-y-4">
          <div>
            <label htmlFor="forgot-email" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
              Email đã đăng ký
            </label>
            <div className="relative">
              <Mail
                className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2 pointer-events-none"
                aria-hidden={true}
              />
              <input
                id="forgot-email"
                type="email"
                required
                autoComplete="email"
                aria-invalid={Boolean(emailError)}
                aria-describedby={emailError ? 'forgot-email-err' : undefined}
                value={email}
                onChange={(e) => {
                  setEmail(e.target.value)
                  if (emailError) setEmailError(undefined)
                }}
                onBlur={() => setEmail((prev) => normalizeEmail(prev))}
                placeholder="thanh.dd@kancrew.vn"
                className={`w-full pl-9 pr-3 py-2.5 rounded-lg bg-[#FFFDF8] border text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706] ${
                  emailError ? 'border-[#B91C1C]' : 'border-[#CBB697]'
                }`}
              />
            </div>
            {emailError && (
              <p id="forgot-email-err" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                {emailError}
              </p>
            )}
          </div>

          <AuthSubmitButton
            loading={submitting}
            idleLabel="Gửi liên kết khôi phục"
            loadingLabel="Đang gửi yêu cầu..."
          />

          <p className="text-center text-xs text-[#6B5848] pt-1">
            Nhớ lại mật khẩu rồi?{' '}
            <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
              Quay lại đăng nhập
            </Link>
          </p>
        </form>
      )}
    </AuthSplitLayout>
  )
}
