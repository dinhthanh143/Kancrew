import React, { useState } from 'react'
import { Link, useNavigate } from 'react-router-dom'
import { KanbanSquare, Lock, Mail, Sparkles, UserCheck } from 'lucide-react'
import { useDispatch } from 'react-redux'
import { switchDemoUser } from '../../store/authSlice'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'

export function LoginPage() {
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const [identifier, setIdentifier] = useState('dinhthanh')
  const [password, setPassword] = useState('Password123!')

  const handleLogin = (e: React.FormEvent) => {
    e.preventDefault()
    const clean = identifier.replace(/^@/, '').trim().toLowerCase()
    const target = ['dinhthanh', 'minhanh', 'vanquy', 'admin'].includes(clean) ? clean : 'dinhthanh'
    dispatch(switchDemoUser(target))
    navigate(target === 'admin' ? '/admin' : '/workspace')
  }

  const handleQuickDemo = (username: string) => {
    dispatch(switchDemoUser(username))
    navigate(username === 'admin' ? '/admin' : '/workspace')
  }

  return (
    <div className="min-h-screen bg-wood-board flex items-center justify-center p-4">
      <div className="w-full max-w-md wood-panel rounded-2xl overflow-hidden">
        <div className="wood-topbar px-6 py-5 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#D97706] flex items-center justify-center shadow">
            <KanbanSquare className="w-6 h-6 text-white" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-[#FDF8F0]">Đăng nhập Kancrew</h1>
            <p className="text-xs text-[#DFD0B8]">Bảng Kanban gỗ ấm áp tích hợp AI &amp; Agentic</p>
          </div>
        </div>

        <form onSubmit={handleLogin} className="p-6 space-y-4">
          <div>
            <label htmlFor="login-id" className="block text-xs font-semibold text-[#2C1E16] mb-1.5">
              Email hoặc @username
            </label>
            <div className="relative">
              <Mail className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="login-id"
                type="text"
                required
                value={identifier}
                onChange={(e) => setIdentifier(e.target.value)}
                placeholder="@dinhthanh hoặc email@domain.vn"
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between mb-1.5">
              <label htmlFor="login-pw" className="block text-xs font-semibold text-[#2C1E16]">
                Mật khẩu
              </label>
              <Link to="/forgot-password" className="text-xs text-[#B45309] hover:underline">
                Quên mật khẩu?
              </Link>
            </div>
            <div className="relative">
              <Lock className="w-4 h-4 text-[#9A8674] absolute left-3 top-1/2 -translate-y-1/2" aria-hidden="true" />
              <input
                id="login-pw"
                type="password"
                required
                value={password}
                onChange={(e) => setPassword(e.target.value)}
                className="w-full pl-9 pr-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-sm text-[#2C1E16] focus:outline-none focus:border-[#D97706]"
              />
            </div>
          </div>

          <WoodyButton type="submit" variant="primary" size="lg" className="w-full">
            Đăng nhập vào Workspace
          </WoodyButton>

          {/* Quick Demo Role Buttons */}
          <div className="pt-4 border-t border-[#E6DAC6]">
            <p className="text-[11px] font-semibold uppercase tracking-wider text-[#6B5848] mb-2 flex items-center gap-1.5">
              <Sparkles className="w-3.5 h-3.5 text-[#D97706]" aria-hidden="true" />
              Truy cập nhanh (Draft Demo Roles)
            </p>
            <div className="grid grid-cols-2 gap-2">
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('dinhthanh')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden="true" />
                Owner (@dinhthanh)
              </WoodyButton>
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('minhanh')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden="true" />
                Member (@minhanh)
              </WoodyButton>
              <WoodyButton type="button" variant="secondary" size="sm" onClick={() => handleQuickDemo('vanquy')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden="true" />
                Viewer (@vanquy)
              </WoodyButton>
              <WoodyButton type="button" variant="wood" size="sm" onClick={() => handleQuickDemo('admin')}>
                <UserCheck className="w-3.5 h-3.5" aria-hidden="true" />
                System Admin
              </WoodyButton>
            </div>
          </div>

          <p className="text-center text-xs text-[#6B5848] pt-2">
            Chưa có tài khoản?{' '}
            <Link to="/register" className="font-semibold text-[#B45309] hover:underline">
              Đăng ký ngay
            </Link>
          </p>
        </form>
      </div>
    </div>
  )
}
