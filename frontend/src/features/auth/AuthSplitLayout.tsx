import React from 'react'
import { KanbanSquare, Layers, ShieldCheck, Sparkles } from 'lucide-react'

interface AuthSplitLayoutProps {
  title: string
  subtitle: string
  children: React.ReactNode
}

const HIGHLIGHTS = [
  {
    icon: Layers,
    title: 'Bảng gỗ Kanban chuẩn Flow',
    description: 'Kiểm soát WIP Limit, phát hiện thẻ tắc nghẽn và theo dõi Cycle Time trực quan.',
  },
  {
    icon: Sparkles,
    title: 'AI Chia Task & Báo cáo tuần',
    description: 'Xem trước HITL trước khi tạo task; số liệu tuần chuẩn xác 100% từ SQL.',
  },
  {
    icon: ShieldCheck,
    title: 'Phiên đăng nhập an toàn',
    description: 'Token lưu trong RAM, Refresh Cookie HttpOnly & phát hiện tái sử dụng phiên.',
  },
]

export function AuthSplitLayout({ title, subtitle, children }: AuthSplitLayoutProps) {
  return (
    <main className="min-h-screen bg-wood-board flex items-center justify-center p-3 sm:p-6">
      <div className="w-full max-w-4xl wood-panel rounded-2xl overflow-hidden grid grid-cols-1 lg:grid-cols-12 shadow-xl">
        {/* Left Walnut Showcase Panel (Desktop) / Compact Topbar (Mobile) */}
        <section
          aria-label="Giới thiệu Kancrew"
          className="lg:col-span-5 wood-topbar p-6 sm:p-8 flex flex-col justify-between gap-6"
        >
          <div className="space-y-4">
            <div className="flex items-center gap-3">
              <div className="w-11 h-11 rounded-xl bg-[#D97706] flex items-center justify-center shadow-md shrink-0">
                <KanbanSquare className="w-6 h-6 text-white" aria-hidden={true} />
              </div>
              <div>
                <span className="text-lg font-bold tracking-tight text-[#FDF8F0] block leading-tight">
                  Kancrew
                </span>
                <span className="text-[11px] text-[#DFD0B8]">Woody Kanban &amp; Agentic AI</span>
              </div>
            </div>

            <div className="hidden lg:block pt-2 space-y-2">
              <h2 className="text-xl font-bold text-[#FDF8F0] leading-snug">
                Không gian Kanban ấm áp, bảo mật chuẩn doanh nghiệp.
              </h2>
              <p className="text-xs text-[#DFD0B8] leading-relaxed">
                Tổ chức công việc nhóm rõ ràng với phân quyền 2 tầng, danh bạ Crew Presets và trợ lý AI kiểm duyệt bởi con người.
              </p>
            </div>
          </div>

          <ul className="hidden lg:space-y-3.5 lg:block">
            {HIGHLIGHTS.map((item) => {
              const Icon = item.icon
              return (
                <li
                  key={item.title}
                  className="flex items-start gap-3 p-3 rounded-xl bg-[#2A1A17]/65 border border-[#6B5848]/40"
                >
                  <div className="w-8 h-8 rounded-lg bg-[#5D4037] text-[#FEF3C7] flex items-center justify-center shrink-0 mt-0.5">
                    <Icon className="w-4 h-4" aria-hidden={true} />
                  </div>
                  <div>
                    <p className="text-xs font-semibold text-[#FDF8F0]">{item.title}</p>
                    <p className="text-[11px] text-[#DFD0B8] mt-0.5 leading-relaxed">
                      {item.description}
                    </p>
                  </div>
                </li>
              )
            })}
          </ul>

          <p className="hidden lg:block text-[11px] text-[#DFD0B8]/80">
            Kancrew Production · Dual-Scope RBAC &amp; HttpOnly Session
          </p>
        </section>

        {/* Right Clean Paper Form Panel */}
        <section className="lg:col-span-7 bg-[#FFFDF8] p-6 sm:p-8 flex flex-col justify-center">
          <div className="mb-6">
            <h1 className="text-xl sm:text-2xl font-bold text-[#2C1E16]">{title}</h1>
            <p className="text-xs sm:text-sm text-[#6B5848] mt-1">{subtitle}</p>
          </div>
          {children}
        </section>
      </div>
    </main>
  )
}
