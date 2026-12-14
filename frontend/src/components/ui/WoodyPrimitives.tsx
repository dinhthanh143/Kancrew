import React, { useEffect, useId, useRef } from 'react'
import { X } from 'lucide-react'
import type { GlobalRole, Priority, ProjectRole } from '../../types/kancrew'

interface ButtonProps extends React.ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: 'primary' | 'secondary' | 'ghost' | 'danger' | 'wood'
  size?: 'sm' | 'md' | 'lg'
}

export function WoodyButton({
  variant = 'primary',
  size = 'md',
  className = '',
  children,
  ...rest
}: ButtonProps) {
  const base =
    'inline-flex items-center justify-center gap-2 font-medium rounded-lg transition-colors cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[#D97706]'

  const variants: Record<NonNullable<ButtonProps['variant']>, string> = {
    primary: 'bg-[#D97706] hover:bg-[#B45309] text-white shadow-sm',
    secondary: 'bg-[#FFFDF8] hover:bg-[#FAF5EB] text-[#2C1E16] border border-[#CBB697]',
    wood: 'bg-[#5D4037] hover:bg-[#4E342E] text-[#FDF8F0] border border-[#3E2723]',
    ghost: 'bg-transparent hover:bg-[#DFD0B8]/60 text-[#2C1E16]',
    danger: 'bg-[#B91C1C] hover:bg-[#991B1B] text-white shadow-sm',
  }

  const sizes: Record<NonNullable<ButtonProps['size']>, string> = {
    sm: 'px-2.5 py-1.5 text-xs',
    md: 'px-3.5 py-2 text-sm',
    lg: 'px-5 py-2.5 text-sm',
  }

  return (
    <button className={`${base} ${variants[variant]} ${sizes[size]} ${className}`} {...rest}>
      {children}
    </button>
  )
}

export function RoleBadge({ role }: { role: ProjectRole | GlobalRole }) {
  const styles: Record<string, string> = {
    OWNER: 'bg-[#FEF3C7] text-[#92400E] border-[#F59E0B]/40',
    MEMBER: 'bg-[#ECFCCB] text-[#3F6212] border-[#84CC16]/40',
    VIEWER: 'bg-[#F5F0E6] text-[#6B5848] border-[#CBB697]',
    SYSTEM_ADMIN: 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]',
    STANDARD_USER: 'bg-[#EFE6D5] text-[#5D4037] border-[#CBB697]',
  }
  return (
    <span
      className={`inline-flex items-center px-2 py-0.5 rounded-md text-[11px] font-semibold border tracking-wide whitespace-nowrap ${styles[role]}`}
    >
      {role}
    </span>
  )
}

export function PriorityBadge({ priority }: { priority: Priority }) {
  const styles: Record<Priority, string> = {
    URGENT: 'bg-[#FEE2E2] text-[#B91C1C] border-[#FCA5A5]',
    HIGH: 'bg-[#FFEDD5] text-[#C2410C] border-[#FDBA74]',
    MEDIUM: 'bg-[#FEF3C7] text-[#B45309] border-[#FCD34D]',
    LOW: 'bg-[#F5F5F4] text-[#57534E] border-[#D6D3D1]',
  }
  return (
    <span
      className={`inline-flex items-center px-1.5 py-0.5 rounded text-[10px] font-semibold border whitespace-nowrap ${styles[priority]}`}
    >
      {priority}
    </span>
  )
}

export function Avatar({
  name,
  username,
  size = 'md',
}: {
  name: string
  username?: string
  size?: 'sm' | 'md' | 'lg'
}) {
  const initials = name
    .split(' ')
    .filter(Boolean)
    .slice(-2)
    .map((n) => n[0]?.toUpperCase())
    .join('')

  const sizes = {
    sm: 'w-6 h-6 text-[10px]',
    md: 'w-8 h-8 text-xs',
    lg: 'w-10 h-10 text-sm',
  }

  return (
    <div
      title={username ? `${name} (@${username})` : name}
      className={`${sizes[size]} rounded-full bg-[#5D4037] text-[#FDF8F0] font-semibold flex items-center justify-center shrink-0 border border-[#CBB697]/60 select-none`}
    >
      {initials || 'KC'}
    </div>
  )
}

export function WoodyModal({
  open,
  onClose,
  title,
  subtitle,
  maxWidth = 'max-w-2xl',
  children,
}: {
  open: boolean
  onClose: () => void
  title: string
  subtitle?: string
  maxWidth?: string
  children: React.ReactNode
}) {
  const titleId = useId()
  const panelRef = useRef<HTMLDivElement>(null)
  const previousFocusRef = useRef<HTMLElement | null>(null)

  useEffect(() => {
    if (!open) return
    previousFocusRef.current = document.activeElement as HTMLElement | null
    panelRef.current?.focus()
    const handleKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onClose()
    }
    window.addEventListener('keydown', handleKey)
    return () => {
      window.removeEventListener('keydown', handleKey)
      previousFocusRef.current?.focus?.()
    }
  }, [open, onClose])

  if (!open) return null

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center p-3 sm:p-4 bg-[#2C1E16]/55 backdrop-blur-[2px]"
      role="dialog"
      aria-modal="true"
      aria-labelledby={titleId}
      onClick={onClose}
    >
      <div
        ref={panelRef}
        tabIndex={-1}
        className={`w-full ${maxWidth} max-h-[90vh] flex flex-col rounded-xl bg-[#FFFDF8] border border-[#CBB697] shadow-2xl overflow-hidden focus:outline-none`}
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex items-start justify-between gap-4 px-5 py-4 bg-[#EFE6D5] border-b border-[#CBB697]">
          <div>
            <h2 id={titleId} className="text-lg font-bold text-[#2C1E16]">
              {title}
            </h2>
            {subtitle && <p className="text-xs text-[#6B5848] mt-0.5">{subtitle}</p>}
          </div>
          <button
            type="button"
            onClick={onClose}
            aria-label="Đóng hộp thoại"
            className="p-1.5 rounded-lg text-[#6B5848] hover:text-[#2C1E16] hover:bg-[#DFD0B8] cursor-pointer"
          >
            <X className="w-5 h-5" />
          </button>
        </div>
        <div className="p-5 overflow-y-auto wood-scroll flex-1">{children}</div>
      </div>
    </div>
  )
}
