import { useEffect, useState } from 'react'
import { AlertCircle, AlertTriangle, CheckCircle2, History, Loader2, RefreshCw, Sparkles } from 'lucide-react'
import { useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  fetchWeeklyReportsApi,
  generateWeeklyReportApi,
  type WeeklyReportApiDto,
} from './boardApi'
import { computeRemainingCooldownSeconds, formatCooldownLabel } from './weeklyReportHelpers'

interface WeeklyReportModalProps {
  open: boolean
  projectId: string
  canRunAi: boolean
  useLiveApi?: boolean
  onClose: () => void
}

export function WeeklyReportModal({
  open,
  projectId,
  canRunAi,
  useLiveApi = false,
  onClose,
}: WeeklyReportModalProps) {
  const toast = useToast()
  const mockReports = useSelector((s: RootState) =>
    s.kancrew.weeklyReports
      .filter((r) => r.projectId === projectId)
      .map((r): WeeklyReportApiDto => ({
        ...r,
        usedFallback: r.aiSummary === null,
        fallbackReason: null,
        cooldownRemainingSeconds: 0,
      })),
  )

  const [liveReports, setLiveReports] = useState<WeeklyReportApiDto[] | null>(null)
  const [loadedProjectId, setLoadedProjectId] = useState<string | null>(null)
  const [selectedReportId, setSelectedReportId] = useState<string | null>(null)
  const [generating, setGenerating] = useState(false)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const [nowMs, setNowMs] = useState(() => Date.now())

  const loading = Boolean(open && useLiveApi && projectId && loadedProjectId !== projectId)

  useEffect(() => {
    if (!open || !useLiveApi || !projectId || loadedProjectId === projectId) {
      return
    }
    let active = true
    fetchWeeklyReportsApi(projectId)
      .then((list) => {
        if (!active) return
        setLiveReports(list)
        setLoadedProjectId(projectId)
        setErrorMessage(null)
        if (list.length > 0) {
          setSelectedReportId(list[0].id)
        }
      })
      .catch((err) => {
        if (!active) return
        setErrorMessage(extractApiError(err).message || 'Không thể tải báo cáo tuần.')
        setLiveReports([])
        setLoadedProjectId(projectId)
      })
    return () => {
      active = false
    }
  }, [open, useLiveApi, projectId, loadedProjectId])

  const reports = useLiveApi ? (liveReports ?? []) : mockReports
  const report = reports.find((r) => r.id === selectedReportId) ?? reports[0] ?? null
  const cooldownSeconds = computeRemainingCooldownSeconds(reports, nowMs)

  useEffect(() => {
    if (!open || cooldownSeconds <= 0) {
      return
    }
    const timer = window.setInterval(() => {
      setNowMs(Date.now())
    }, 1000)
    return () => window.clearInterval(timer)
  }, [open, cooldownSeconds])

  const handleGenerate = async () => {
    if (!useLiveApi) {
      toast.info('Kết nối backend API để tạo báo cáo tuần Hybrid SQL + LLM thật.')
      return
    }
    setGenerating(true)
    setErrorMessage(null)
    try {
      const created = await generateWeeklyReportApi(projectId)
      setLiveReports((prev) => [created, ...(prev ?? [])])
      setSelectedReportId(created.id)
      setNowMs(Date.now())
      if (created.usedFallback) {
        toast.info('Đã lưu báo cáo với số liệu SQL (AI summary tạm dùng fallback).')
      } else {
        toast.success('Đã tạo báo cáo tiến độ tuần mới!')
      }
    } catch (err) {
      const msg = extractApiError(err).message || 'Không thể tạo báo cáo tuần.'
      setErrorMessage(msg)
      toast.error(msg)
    } finally {
      setGenerating(false)
    }
  }

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="AI 2 — Báo cáo tiến độ tuần & Cảnh báo task trễ"
      subtitle="Kiến trúc Hybrid: Số liệu tính chính xác 100% từ SQL + Nhận xét phân tích từ LLM"
      maxWidth="max-w-4xl"
    >
      {errorMessage && (
        <div
          className="mb-4 p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] flex items-center gap-2"
          role="alert"
        >
          <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
          <span>{errorMessage}</span>
        </div>
      )}

      {loading ? (
        <div className="space-y-4" aria-busy="true" aria-label="Đang tải báo cáo tuần">
          <div className="grid grid-cols-3 md:grid-cols-6 gap-2.5">
            {[0, 1, 2, 3, 4, 5].map((i) => (
              <div key={i} className="h-16 rounded-xl bg-[#DFD0B8]/60 animate-pulse" />
            ))}
          </div>
          <div className="h-44 rounded-xl bg-[#DFD0B8]/60 animate-pulse" />
        </div>
      ) : !report ? (
        <div className="p-8 text-center space-y-4">
          <p className="text-sm text-[#6B5848]">Chưa có báo cáo tuần nào cho Project này.</p>
          {canRunAi && (
            <WoodyButton
              type="button"
              variant="primary"
              onClick={() => void handleGenerate()}
              disabled={generating || cooldownSeconds > 0}
            >
              {generating ? (
                <Loader2 className="w-4 h-4 animate-spin" aria-hidden="true" />
              ) : (
                <Sparkles className="w-4 h-4" aria-hidden="true" />
              )}
              {generating ? 'Đang tổng hợp SQL & AI...' : 'Tạo báo cáo tuần ngay'}
            </WoodyButton>
          )}
        </div>
      ) : (
        <div className="space-y-5">
          {/* History Snapshots Switcher */}
          {reports.length > 1 && (
            <div className="flex flex-wrap items-center gap-2 pb-2 border-b border-[#E6DAC6]">
              <span className="inline-flex items-center gap-1 text-xs font-semibold text-[#5D4037]">
                <History className="w-3.5 h-3.5" aria-hidden="true" />
                Lịch sử snapshot:
              </span>
              {reports.slice(0, 6).map((item) => {
                const selected = item.id === report.id
                return (
                  <button
                    key={item.id}
                    type="button"
                    onClick={() => setSelectedReportId(item.id)}
                    className={`px-2.5 py-1 rounded-lg text-[11px] font-medium border cursor-pointer transition-colors ${
                      selected
                        ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                        : 'bg-[#FFFDF8] text-[#2C1E16] border-[#CBB697] hover:bg-[#EFE6D5]'
                    }`}
                  >
                    {item.periodEnd} · {item.triggerType === 'SCHEDULED' ? 'Cron' : 'On-demand'}
                  </button>
                )
              })}
            </div>
          )}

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

          {/* LLM Reasoning or Graceful Fallback Banner */}
          {report.aiSummary ? (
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
                    {report.aiSummary.bottlenecks.length === 0 && report.aiSummary.lateAlerts.length === 0 && (
                      <li className="text-[#6B5848]">Không ghi nhận điểm nghẽn hoặc task trễ nghiêm trọng.</li>
                    )}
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
          ) : (
            <div className="p-4 rounded-xl bg-[#FEF3C7]/70 border border-[#F59E0B]/50 text-xs text-[#92400E] flex items-start gap-2">
              <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-[#D97706]" aria-hidden="true" />
              <div className="space-y-1">
                <p className="font-bold">Chế độ Graceful Fallback (Chỉ hiển thị số liệu SQL)</p>
                <p>
                  {report.fallbackReason ||
                    'Phần phân tích AI tạm thời không khả dụng, nhưng toàn bộ 6 chỉ số SQL phía trên vẫn được tính chính xác 100% từ cơ sở dữ liệu.'}
                </p>
              </div>
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-3 pt-3 border-t border-[#E6DAC6]">
            <span className="text-xs text-[#6B5848]">
              Kỳ: {report.periodStart} → {report.periodEnd} · Trigger: {report.triggerType} · Bởi{' '}
              <span className="font-mono-code font-semibold">@{report.triggeredByUsername}</span>
            </span>
            {canRunAi && (
              <WoodyButton
                type="button"
                variant="primary"
                size="sm"
                onClick={() => void handleGenerate()}
                disabled={generating || cooldownSeconds > 0}
              >
                {generating ? (
                  <Loader2 className="w-3.5 h-3.5 animate-spin" aria-hidden="true" />
                ) : (
                  <RefreshCw className="w-3.5 h-3.5" aria-hidden="true" />
                )}
                {generating ? 'Đang chạy...' : formatCooldownLabel(cooldownSeconds)}
              </WoodyButton>
            )}
          </div>
        </div>
      )}
    </WoodyModal>
  )
}
