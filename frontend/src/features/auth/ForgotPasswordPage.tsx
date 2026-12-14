import React, { useState } from 'react'
import { Link } from 'react-router-dom'
import { CheckCircle2, KanbanSquare, Mail } from 'lucide-react'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'

export function ForgotPasswordPage() {
  const [email, setEmail] = useState('')
  const [sent, setSent] = useState(false)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (email.trim()) setSent(true)
  }

  return (
    <div className="min-h-screen bg-wood-board flex items-center justify-center p-4">
      <div className="w-full max-w-md wood-panel rounded-2xl overflow-hidden">
        <div className="wood-topbar px-6 py-5 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#D97706] flex items-center justify-center shadow">
            <KanbanSquare className="w-6 h-6 text-white" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-[#FDF8F0]">Khôi phục mật khẩu</h1>
            <p className="text-xs text-[#DFD0B8]">Nhận liên kết đặt lại mật khẩu qua Email</p>
          </div>
        </div>

        <div className="p-6">
          {sent ? (
            <div className="text-center space-y-4">
              <CheckCircle2 className="w-12 h-12 text-[#3F6212] mx-auto" aria-hidden="true" />
              <p className="text-sm text-[#2C1E16]">
                Nếu email <strong>{email}</strong> tồn tại trên hệ thống, liên kết đặt lại mật khẩu đã được gửi.
              </p>
              <Link to="/login" className="inline-block text-sm font-semibold text-[#B45309] hover:underline">
                Quay lại trang Đăng nhập
              </Link>
            </div>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label htmlFor="forgot-email" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
                  Email đã đăng ký
                </label>
                <div className="relative">
                  <Mail className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
                  <input
                    id="forgot-email"
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="thanh.dd@kancrew.vn"
                    className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
                  />
                </div>
              </div>
              <WoodyButton type="submit" variant="primary" size="lg" className="w-full">
                Gửi liên kết khôi phục
              </WoodyButton>
              <p className="text-center text-xs text-[#6B5848]">
                <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
                  Quay lại đăng nhập
                </Link>
              </p>
            </form>
          )}
        </div>
      </div>
    </div>
  )
}
