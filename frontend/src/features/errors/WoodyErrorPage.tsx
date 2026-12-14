import { Link, useNavigate } from 'react-router-dom'
import { ArrowLeft, Home, type LucideIcon } from 'lucide-react'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'

export function WoodyErrorPage({
  code,
  badge,
  title,
  description,
  icon: Icon,
  accentClass = 'bg-[#D97706]',
}: {
  code: '403' | '404'
  badge: string
  title: string
  description: string
  icon: LucideIcon
  accentClass?: string
}) {
  const navigate = useNavigate()

  return (
    <main className="min-h-[calc(100vh-3.5rem)] bg-wood-board flex items-center justify-center p-6">
      <section className="w-full max-w-lg wood-panel rounded-2xl overflow-hidden border-[#CBB697]">
        <div className="wood-topbar px-6 py-4 flex items-center justify-between gap-3">
          <div className="flex items-center gap-3">
            <div className={`w-9 h-9 rounded-lg ${accentClass} flex items-center justify-center text-white`}>
              <Icon className="w-5 h-5" aria-hidden={true} />
            </div>
            <div>
              <p className="text-[11px] font-mono-code uppercase tracking-wider text-[#DFD0B8]">
                {badge}
              </p>
              <h1 className="text-base font-bold text-[#FDF8F0]">{title}</h1>
            </div>
          </div>
          <span className="font-mono-code text-lg font-bold px-2.5 py-1 rounded-lg bg-[#2A1A17] text-[#FEF3C7] border border-[#6B5848]/60">
            {code}
          </span>
        </div>

        <div className="p-6 space-y-5">
          <p className="text-sm text-[#2C1E16] leading-relaxed">{description}</p>

          <div className="flex flex-wrap items-center gap-2.5">
            <Link
              to="/workspace"
              className="inline-flex items-center justify-center gap-2 px-4 py-2 text-sm font-medium rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white shadow-sm transition-colors focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#D97706]"
            >
              <Home className="w-4 h-4" aria-hidden={true} />
              Về Workspace
            </Link>
            <WoodyButton variant="secondary" onClick={() => navigate(-1)}>
              <ArrowLeft className="w-4 h-4" aria-hidden={true} />
              Quay lại trang trước
            </WoodyButton>
          </div>
        </div>
      </section>
    </main>
  )
}
