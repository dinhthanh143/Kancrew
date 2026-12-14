import React, { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { AtSign, KanbanSquare, Lock, Mail, User } from 'lucide-react'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'

export function RegisterPage() {
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [fullName, setFullName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')

  const usernameValid = /^[a-z0-9._-]{3,30}$/.test(username)

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault()
    if (!usernameValid) return
    navigate('/workspace')
  }

  return (
    <div className="min-h-screen bg-wood-board flex items-center justify-center p-4">
      <div className="w-full max-w-md wood-panel rounded-2xl overflow-hidden">
        <div className="wood-topbar px-6 py-5 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#D97706] flex items-center justify-center shadow">
            <KanbanSquare className="w-6 h-6 text-white" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-[#FDF8F0]">Tạo tài khoản Kancrew</h1>
            <p className="text-xs text-[#DFD0B8]">Định danh bằng @username duy nhất</p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="p-6 space-y-4">
          <div>
            <label htmlFor="reg-username" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Username (dùng cho @mention &amp; Invite)
            </label>
            <div className="relative">
              <AtSign className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="reg-username"
                type="text"
                required
                aria-invalid={username.length > 0 && !usernameValid}
                aria-describedby={username.length > 0 && !usernameValid ? 'reg-username-error' : undefined}
                value={username}
                onChange={(e) => setUsername(e.target.value.toLowerCase())}
                placeholder="dinhthanh"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm font-mono-code text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
            {username.length > 0 && !usernameValid && (
              <p id="reg-username-error" role="alert" className="text-[11px] text-[#B91C1C] mt-1">
                Chỉ dùng chữ thường a-z, số 0-9, dấu chấm, gạch dưới hoặc gạch ngang (3–30 ký tự).
              </p>
            )}
          </div>

          <div>
            <label htmlFor="reg-fullname" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Họ và tên
            </label>
            <div className="relative">
              <User className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="reg-fullname"
                type="text"
                required
                value={fullName}
                onChange={(e) => setFullName(e.target.value)}
                placeholder="Đinh Đình Thành"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <div>
            <label htmlFor="reg-email" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Email
            </label>
            <div className="relative">
              <Mail className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="reg-email"
                type="email"
                required
                value={email}
                onChange={(e) => setEmail(e.target.value)}
                placeholder="thanh.dd@kancrew.vn"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <div>
            <label htmlFor="reg-pw" className="block text-xs font-semibold text-[#2C1E16] mb-1">
              Mật khẩu
            </label>
            <div className="relative">
              <Lock className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="reg-pw"
                type="password"
                required
                minLength={8}
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                placeholder="Tối thiểu 8 ký tự"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <WoodyButton type="submit" variant="primary" size="lg" className="w-full">
            Đăng ký tài khoản
          </WoodyButton>

          <p className="text-center text-xs text-[#6B5848]">
            Đã có tài khoản?{' '}
            <Link to="/login" className="font-semibold text-[#B45309] hover:underline">
              Đăng nhập
            </Link>
          </p>
        </form>
      </div>
    </div>
  )
}
