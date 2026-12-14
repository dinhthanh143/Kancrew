import React from 'react'
import type { LucideIcon } from 'lucide-react'

export function WoodySkeleton({ className = 'h-4 w-full' }: { className?: string }) {
  return (
    <div
      aria-hidden={true}
      className={`rounded-lg bg-[#DFD0B8]/80 animate-pulse ${className}`}
    />
  )
}

export function WorkspaceSkeleton() {
  return (
    <div aria-busy={true} aria-label="Đang tải danh sách dự án" className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-5">
      {[0, 1, 2].map((idx) => (
        <div key={idx} className="wood-card rounded-xl p-5 space-y-4">
          <div className="flex items-center justify-between">
            <div className="flex items-center gap-2">
              <WoodySkeleton className="h-5 w-12" />
              <WoodySkeleton className="h-5 w-16" />
            </div>
            <WoodySkeleton className="h-5 w-16 rounded-full" />
          </div>
          <div className="space-y-2">
            <WoodySkeleton className="h-5 w-3/4" />
            <WoodySkeleton className="h-3.5 w-full" />
            <WoodySkeleton className="h-3.5 w-2/3" />
          </div>
          <div className="pt-3 border-t border-[#E6DAC6] space-y-3">
            <div className="flex justify-between">
              <WoodySkeleton className="h-3.5 w-24" />
              <WoodySkeleton className="h-3.5 w-16" />
            </div>
            <WoodySkeleton className="h-9 w-full" />
          </div>
        </div>
      ))}
    </div>
  )
}

export function BoardSkeleton() {
  return (
    <div aria-busy={true} aria-label="Đang tải bảng Kanban" className="flex gap-4 overflow-x-auto pb-4">
      {[0, 1, 2, 3].map((col) => (
        <div key={col} className="wood-column w-80 shrink-0 rounded-xl p-3 space-y-3">
          <div className="flex items-center justify-between px-1">
            <WoodySkeleton className="h-5 w-28" />
            <WoodySkeleton className="h-5 w-12" />
          </div>
          {[0, 1, 2].map((card) => (
            <div key={card} className="wood-card rounded-lg p-3 space-y-2.5">
              <div className="flex items-center gap-2">
                <WoodySkeleton className="h-4 w-12" />
                <WoodySkeleton className="h-4 w-14" />
              </div>
              <WoodySkeleton className="h-4 w-5/6" />
              <div className="flex items-center justify-between pt-1">
                <WoodySkeleton className="h-3.5 w-20" />
                <WoodySkeleton className="h-6 w-6 rounded-full" />
              </div>
            </div>
          ))}
        </div>
      ))}
    </div>
  )
}

export function TaskListSkeleton({ rows = 5 }: { rows?: number }) {
  return (
    <div aria-busy={true} aria-label="Đang tải danh sách công việc" className="wood-panel rounded-xl divide-y divide-[#E6DAC6]">
      {Array.from({ length: rows }).map((_, idx) => (
        <div key={idx} className="p-4 flex flex-col sm:flex-row sm:items-center justify-between gap-3">
          <div className="space-y-2 flex-1">
            <div className="flex items-center gap-2">
              <WoodySkeleton className="h-5 w-14" />
              <WoodySkeleton className="h-5 w-16" />
              <WoodySkeleton className="h-5 w-32" />
            </div>
            <WoodySkeleton className="h-4 w-2/3" />
          </div>
          <WoodySkeleton className="h-8 w-24 shrink-0" />
        </div>
      ))}
    </div>
  )
}

export function EmptyState({
  icon: Icon,
  title,
  description,
  action,
  secondaryAction,
  tone = 'neutral',
}: {
  icon: LucideIcon
  title: string
  description: string
  action?: React.ReactNode
  secondaryAction?: React.ReactNode
  tone?: 'neutral' | 'success' | 'warning'
}) {
  const iconTone: Record<'neutral' | 'success' | 'warning', string> = {
    neutral: 'bg-[#EFE6D5] text-[#5D4037] border-[#CBB697]',
    success: 'bg-[#ECFCCB] text-[#3F6212] border-[#84CC16]/40',
    warning: 'bg-[#FEF3C7] text-[#B45309] border-[#F59E0B]/40',
  }

  return (
    <div className="wood-panel rounded-xl p-8 sm:p-10 text-center space-y-3">
      <div
        className={`w-12 h-12 rounded-xl mx-auto flex items-center justify-center border ${iconTone[tone]}`}
      >
        <Icon className="w-6 h-6" aria-hidden={true} />
      </div>
      <div className="space-y-1 max-w-md mx-auto">
        <h2 className="text-base font-bold text-[#2C1E16]">{title}</h2>
        <p className="text-xs sm:text-sm text-[#6B5848] leading-relaxed">{description}</p>
      </div>
      {(action || secondaryAction) && (
        <div className="pt-2 flex flex-wrap items-center justify-center gap-2.5">
          {action}
          {secondaryAction}
        </div>
      )}
    </div>
  )
}
