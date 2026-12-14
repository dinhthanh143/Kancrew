import { useState } from 'react'
import { AlertTriangle, CheckCircle2, RefreshCw, Send, Sparkles } from 'lucide-react'
import { useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'

export function WeeklyReportModal({
  open,
  projectId,
  canRunAi,
  onClose,
}: {
  open: boolean
  projectId: string
  canRunAi: boolean
  onClose: () => void
}) {
  const reports = useSelector((s: RootState) =>
    s.kancrew.weeklyReports.filter((r) => r.projectId === projectId),
  )
  const report = reports[0]
  const [sentNotice, setSentNotice] = useState(false)

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="AI 2 — Báo cáo tiến độ tuần & Cảnh báo task trễ"
      subtitle="Kiến trúc Hybrid: Số liệu tính chính xác 100% từ SQL + Nhận xét phân tích từ LLM"
      maxWidth="max-w-3xl"
    >
      {!report ? (
        <div className="p-8 text-center text-sm text-[#6B5848]">
          Chưa có báo cáo tuần nào cho Project này.
        </div>
      ) : (
        <div className="space-y-5">
          {/* Deterministic SQL Metrics */}
          <div className="grid grid-cols-2 sm:grid-cols-3 md:grid-cols-6 gap-2.5">
            {[
              { label: 'Tổng Task', val: report.deterministicMetrics.totalTasks, color: 'text-[#2C1E16]' },
              { label: 'Xong tuần này', val: report.deterministicMetrics.completedThisWeek, color: 'text-[#3F6212]' },
              { label: 'Đúng hạn', val: `${report.deterministicMetrics.onTimeRate}%`, color: 'text-[#3F6212]' },
              { label: 'Quá hạn', val: report.deterministicMetrics.overdueCount, color: 'text-[#B91C1C]' },
              { label: 'Blocked', val: report.deterministicMetrics.blockedCount, color: 'text-[#B91C1C]' },
              { label: 'Cycle Time', val: `${report.deterministicMetrics.avgCycleTimeDays}d`, color: 'text-[#D97706]' },
            ].map((m) => (
              <div key={m.label} className="p-3 rounded-xl bg-[#EFE6D5] border border-[#CBB697] text-center">
                <p className="text-[11px] text-[#6B5848]">{m.label}</p>
                <p className={`text-lg font-bold font-mono-code mt-0.5 ${m.color}`}>{m.val}</p>
              </div>
            ))}
          </div>

          {/* LLM Reasoning */}
          {report.aiSummary && (
            <div className="space-y-4">
              <div className="p-4 rounded-xl bg-[#FEF3C7]/60 border border-[#F59E0B]/40 space-y-1.5">
                <p className="text-xs font-bold text-[#92400E] flex items-center gap-1.5">
                  <Sparkles className="w-4 h-4" aria-hidden="true" />
                  Tóm tắt điều hành (AI Executive Summary)
                </p>
                <p className="text-sm text-[#2C1E16] leading-relaxed">{report.aiSummary.executiveSummary}</p>
              </div>

              <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <div className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FCA5A5] space-y-2">
                  <p className="text-xs font-bold text-[#B91C1C] flex items-center gap-1.5">
                    <AlertTriangle className="w-4 h-4" aria-hidden="true" />
                    Cảnh báo Task Trễ &amp; Nút thắt
                  </p>
                  <ul className="space-y-1.5 text-xs text-[#2C1E16] list-disc pl-4">
                    {report.aiSummary.bottlenecks.map((b, i) => (
                      <li key={i}>{b}</li>
                    ))}
                    {report.aiSummary.lateAlerts.map((l, i) => (
                      <li key={`late-${i}`} className="font-medium text-[#B91C1C]">
                        {l}
                      </li>
                    ))}
                  </ul>
                </div>

                <div className="p-4 rounded-xl bg-[#ECFCCB]/60 border border-[#84CC16]/40 space-y-2">
                  <p className="text-xs font-bold text-[#3F6212] flex items-center gap-1.5">
                    <CheckCircle2 className="w-4 h-4" aria-hidden="true" />
                    Trọng tâm tuần tới
                  </p>
                  <ul className="space-y-1.5 text-xs text-[#2C1E16] list-disc pl-4">
                    {report.aiSummary.nextWeekFocus.map((f, i) => (
                      <li key={i}>{f}</li>
                    ))}
                  </ul>
                </div>
              </div>
            </div>
          )}

          {sentNotice && (
            <div className="p-3 rounded-lg bg-[#ECFCCB] border border-[#84CC16] text-xs font-semibold text-[#3F6212]">
              Đã gửi tóm tắt báo cáo tuần qua Email &amp; Zalo Bot Webhook (mô phỏng).
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-[#E6DAC6]">
            <span className="text-xs text-[#6B5848]">
              Kỳ: {report.periodStart} → {report.periodEnd} · Trigger: {report.triggerType}
            </span>
            {canRunAi && (
              <div className="flex items-center gap-2">
                <WoodyButton variant="secondary" size="sm" onClick={() => setSentNotice(true)}>
                  <Send className="w-3.5 h-3.5" aria-hidden="true" />
                  Gửi Email &amp; Zalo Webhook
                </WoodyButton>
                <WoodyButton variant="primary" size="sm">
                  <RefreshCw className="w-3.5 h-3.5" aria-hidden="true" />
                  Chạy lại (Cooldown 15p)
                </WoodyButton>
              </div>
            )}
          </div>
        </div>
      )}
    </WoodyModal>
  )
}
