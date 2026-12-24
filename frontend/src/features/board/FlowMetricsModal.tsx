import { useEffect, useState } from 'react'
import { AlertTriangle, BarChart3, Clock, Flame, RefreshCw } from 'lucide-react'
import { MOCK_COLUMN_CYCLE_TIME, MOCK_FLOW_THROUGHPUT } from '../../data/mockData'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { extractApiError } from '../../lib/apiError'
import { fetchFlowMetricsApi, type FlowMetricsResponseDto } from './boardApi'
import { validateMetricsDateRange } from './importHelpers'

interface FlowMetricsModalProps {
  open: boolean
  projectId?: string
  useLiveApi?: boolean
  onClose: () => void
}

const WEEK_PRESETS = [4, 8, 12] as const

export function FlowMetricsModal({
  open,
  projectId,
  useLiveApi = false,
  onClose,
}: FlowMetricsModalProps) {
  const [weeks, setWeeks] = useState<number>(8)
  const [fromDate, setFromDate] = useState('')
  const [toDate, setToDate] = useState('')
  const [refreshTick, setRefreshTick] = useState(0)

  const [metrics, setMetrics] = useState<FlowMetricsResponseDto | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [loadedQueryKey, setLoadedQueryKey] = useState<string | null>(null)

  const dateError = validateMetricsDateRange(fromDate, toDate)
  const currentQueryKey = `${projectId ?? ''}:${weeks}:${fromDate}:${toDate}:${refreshTick}`
  const loading = Boolean(open && useLiveApi && projectId && !dateError && loadedQueryKey !== currentQueryKey)

  useEffect(() => {
    if (!open || !useLiveApi || !projectId || dateError) {
      return
    }
    let active = true
    const hasCustomRange = Boolean(fromDate || toDate)
    const params = hasCustomRange
      ? { from: fromDate || undefined, to: toDate || undefined }
      : { weeks }

    fetchFlowMetricsApi(projectId, params)
      .then((data) => {
        if (!active) return
        setMetrics(data)
        setError(null)
        setLoadedQueryKey(currentQueryKey)
      })
      .catch((err) => {
        if (!active) return
        const apiErr = extractApiError(err)
        setError(apiErr.message)
        setLoadedQueryKey(currentQueryKey)
      })

    return () => {
      active = false
    }
  }, [open, useLiveApi, projectId, weeks, fromDate, toDate, refreshTick, dateError, currentQueryKey])

  const throughputData = useLiveApi && metrics ? metrics.weeklyThroughput : MOCK_FLOW_THROUGHPUT
  const cycleTimeData = useLiveApi && metrics
    ? metrics.columnCycleTimes
    : MOCK_COLUMN_CYCLE_TIME.map((c, idx) => ({
        columnId: `mock-${idx}`,
        columnName: c.columnName,
        position: idx,
        wipLimit: null,
        doneColumn: c.columnName.toLowerCase() === 'done',
        taskCount: idx + 1,
        avgDays: c.avgDays,
        maxDays: Number((c.avgDays * 1.4).toFixed(1)),
      }))

  const wipAgingData = useLiveApi && metrics
    ? metrics.wipAging
    : [
        { bucket: '0-3d', label: '0–3 ngày (Bình thường)', count: 5, percentage: 62.5 },
        { bucket: '4-7d', label: '4–7 ngày (Cảnh báo)', count: 2, percentage: 25 },
        { bucket: '>7d', label: 'Trên 7 ngày (Tắc nghẽn)', count: 1, percentage: 12.5 },
      ]

  const oldestTasks = useLiveApi && metrics ? metrics.oldestWipTasks : []
  const summary = useLiveApi && metrics ? metrics.summary : null
  const bottleneckColumn =
    summary?.bottleneckColumnName ??
    cycleTimeData
      .filter((c) => !c.doneColumn && c.avgDays > 0)
      .sort((a, b) => b.avgDays - a.avgDays)[0]?.columnName ??
    null

  const maxThroughput = Math.max(
    ...throughputData.flatMap((p) => [p.completed, p.created]),
    1,
  )
  const maxDays = Math.max(...cycleTimeData.map((c) => c.avgDays), 1)

  const handleSelectWeekPreset = (preset: number) => {
    setFromDate('')
    setToDate('')
    setWeeks(preset)
  }

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="Flow Metrics — Throughput, Cycle Time & WIP Aging"
      subtitle="Đo lường hiệu suất luồng Kanban theo thời gian thực từ dữ liệu SQL backend"
      maxWidth="max-w-4xl"
    >
      <div className="space-y-5">
        {/* Filter Controls */}
        <div className="flex flex-wrap items-end justify-between gap-3 p-3 rounded-xl bg-[#EFE6D5]/80 border border-[#CBB697]">
          <div className="flex flex-wrap items-center gap-1.5" role="group" aria-label="Chọn nhanh số tuần">
            {WEEK_PRESETS.map((preset) => {
              const active = !fromDate && !toDate && weeks === preset
              return (
                <button
                  key={preset}
                  type="button"
                  aria-pressed={active}
                  onClick={() => handleSelectWeekPreset(preset)}
                  className={`px-2.5 py-1.5 rounded-lg text-xs font-semibold border cursor-pointer transition-colors ${
                    active
                      ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                      : 'bg-[#FFFDF8] text-[#2C1E16] border-[#CBB697] hover:bg-[#FAF5EB]'
                  }`}
                >
                  {preset} tuần
                </button>
              )
            })}
          </div>

          <div className="flex flex-wrap items-end gap-2">
            <div>
              <label htmlFor="metrics-from-date" className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                Từ ngày
              </label>
              <input
                id="metrics-from-date"
                type="date"
                value={fromDate}
                onChange={(e) => setFromDate(e.target.value)}
                className="px-2 py-1 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs text-[#2C1E16]"
              />
            </div>
            <div>
              <label htmlFor="metrics-to-date" className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                Đến ngày
              </label>
              <input
                id="metrics-to-date"
                type="date"
                value={toDate}
                onChange={(e) => setToDate(e.target.value)}
                className="px-2 py-1 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs text-[#2C1E16]"
              />
            </div>
            {useLiveApi && (
              <WoodyButton
                type="button"
                size="sm"
                variant="secondary"
                onClick={() => setRefreshTick((n) => n + 1)}
                disabled={Boolean(dateError) || loading}
                aria-label="Làm mới Flow Metrics"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} aria-hidden="true" />
                Làm mới
              </WoodyButton>
            )}
          </div>
        </div>

        {dateError && (
          <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] font-medium" role="alert">
            {dateError}
          </div>
        )}

        {error && !loading && (
          <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] flex items-center justify-between gap-2 text-xs text-[#B91C1C]" role="alert">
            <span>{error}</span>
            <WoodyButton type="button" size="sm" variant="secondary" onClick={() => setRefreshTick((n) => n + 1)}>
              Thử lại
            </WoodyButton>
          </div>
        )}

        {loading ? (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-4" aria-busy="true" aria-label="Đang tải Flow Metrics">
            {[0, 1, 2, 3].map((idx) => (
              <div key={idx} className="h-44 rounded-xl bg-[#DFD0B8]/60 border border-[#CBB697] animate-pulse" />
            ))}
          </div>
        ) : (
          <>
            {/* KPI Summary Row */}
            {summary && (
              <div className="grid grid-cols-2 sm:grid-cols-5 gap-2.5">
                <KpiTile label="Tổng Task" value={String(summary.totalTasks)} />
                <KpiTile label="Hoàn thành" value={String(summary.completedTasks)} accent="text-[#3F6212]" />
                <KpiTile label="Đang làm (WIP)" value={String(summary.activeWipTasks)} />
                <KpiTile
                  label="Blocked / Quá hạn"
                  value={`${summary.blockedTasks} / ${summary.overdueTasks}`}
                  accent={summary.blockedTasks + summary.overdueTasks > 0 ? 'text-[#B91C1C]' : undefined}
                />
                <KpiTile label="Cycle Time TB" value={`${summary.avgCycleTimeDays}d`} accent="text-[#D97706]" />
              </div>
            )}

            <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
              {/* Throughput */}
              <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-3.5">
                <div className="flex items-center justify-between">
                  <h3 className="text-sm font-bold text-[#2C1E16] flex items-center gap-1.5">
                    <BarChart3 className="w-4 h-4 text-[#D97706]" aria-hidden="true" />
                    Throughput theo tuần
                  </h3>
                  <div className="flex items-center gap-3 text-[11px]">
                    <span className="inline-flex items-center gap-1">
                      <span className="w-2.5 h-2.5 rounded-xs bg-[#3F6212]" /> Hoàn thành
                    </span>
                    <span className="inline-flex items-center gap-1">
                      <span className="w-2.5 h-2.5 rounded-xs bg-[#D97706]" /> Tạo mới
                    </span>
                  </div>
                </div>

                {throughputData.length === 0 ? (
                  <p className="text-xs text-[#6B5848]">Chưa có dữ liệu Throughput trong khoảng thời gian này.</p>
                ) : (
                  <div className="space-y-2.5 max-h-64 overflow-y-auto wood-scroll pr-1">
                    {throughputData.map((pt, i) => (
                      <div key={'weekStart' in pt ? String(pt.weekStart) : `${pt.week}-${i}`} className="space-y-1">
                        <div className="flex justify-between text-xs font-medium text-[#2C1E16]">
                          <span>{pt.week}</span>
                          <span className="font-mono-code text-[#6B5848]">
                            {pt.completed} xong / {pt.created} mới
                          </span>
                        </div>
                        <div className="space-y-1">
                          <div className="h-2 rounded-full bg-[#E6DAC6] overflow-hidden">
                            <div
                              className="h-full bg-[#3F6212] rounded-full transition-all"
                              style={{ width: `${(pt.completed / maxThroughput) * 100}%` }}
                            />
                          </div>
                          <div className="h-2 rounded-full bg-[#E6DAC6] overflow-hidden">
                            <div
                              className="h-full bg-[#D97706] rounded-full transition-all"
                              style={{ width: `${(pt.created / maxThroughput) * 100}%` }}
                            />
                          </div>
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>

              {/* Column Cycle Time */}
              <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-3.5">
                <div className="flex items-center justify-between gap-2">
                  <h3 className="text-sm font-bold text-[#2C1E16] flex items-center gap-1.5">
                    <Clock className="w-4 h-4 text-[#5D4037]" aria-hidden="true" />
                    Cycle Time theo cột (ngày)
                  </h3>
                  {bottleneckColumn && (
                    <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-[#FEF3C7] text-[#B45309] border border-[#F59E0B]/40 text-[11px] font-semibold">
                      <Flame className="w-3 h-3" aria-hidden="true" />
                      Nghẽn: {bottleneckColumn}
                    </span>
                  )}
                </div>

                {cycleTimeData.length === 0 ? (
                  <p className="text-xs text-[#6B5848]">Dự án chưa có cột Kanban nào.</p>
                ) : (
                  <div className="space-y-2.5 max-h-64 overflow-y-auto wood-scroll pr-1">
                    {cycleTimeData.map((col) => (
                      <div key={col.columnId} className="space-y-1">
                        <div className="flex justify-between text-xs font-medium text-[#2C1E16]">
                          <span className="truncate">
                            {col.columnName}{' '}
                            <span className="text-[11px] text-[#6B5848]">({col.taskCount} thẻ)</span>
                          </span>
                          <span className="font-mono-code font-bold text-[#5D4037] shrink-0">
                            TB {col.avgDays}d · Max {col.maxDays}d
                          </span>
                        </div>
                        <div className="h-2.5 rounded-full bg-[#E6DAC6] overflow-hidden">
                          <div
                            className={`h-full rounded-full transition-all ${
                              !col.doneColumn && col.avgDays > 3 ? 'bg-[#B91C1C]' : 'bg-[#5D4037]'
                            }`}
                            style={{ width: `${Math.min(100, (col.avgDays / maxDays) * 100)}%` }}
                          />
                        </div>
                      </div>
                    ))}
                  </div>
                )}
              </div>
            </div>

            {/* WIP Aging & Oldest Active Tasks */}
            <div className="grid grid-cols-1 md:grid-cols-2 gap-5">
              <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-3">
                <h3 className="text-sm font-bold text-[#2C1E16]">Phân bố WIP Aging (thẻ chưa Done)</h3>
                <div className="space-y-2.5">
                  {wipAgingData.map((b) => {
                    const barColor =
                      b.bucket === '>7d'
                        ? 'bg-[#B91C1C]'
                        : b.bucket === '4-7d'
                          ? 'bg-[#D97706]'
                          : 'bg-[#3F6212]'
                    return (
                      <div key={b.bucket} className="space-y-1">
                        <div className="flex justify-between text-xs text-[#2C1E16]">
                          <span className="font-medium">{b.label}</span>
                          <span className="font-mono-code text-[#6B5848]">
                            {b.count} thẻ ({b.percentage}%)
                          </span>
                        </div>
                        <div className="h-2.5 rounded-full bg-[#E6DAC6] overflow-hidden">
                          <div
                            className={`h-full rounded-full ${barColor}`}
                            style={{ width: `${Math.min(100, b.percentage)}%` }}
                          />
                        </div>
                      </div>
                    )
                  })}
                </div>
              </div>

              <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-3">
                <h3 className="text-sm font-bold text-[#2C1E16]">Top thẻ WIP lưu trú lâu nhất</h3>
                {oldestTasks.length === 0 ? (
                  <p className="text-xs text-[#6B5848]">
                    {useLiveApi
                      ? 'Không có thẻ đang hoạt động nào vượt ngưỡng hoặc đang chờ xử lý.'
                      : 'Kết nối backend API để xem danh sách từng thẻ WIP tồn đọng lâu nhất.'}
                  </p>
                ) : (
                  <ul className="space-y-2 max-h-44 overflow-y-auto wood-scroll pr-1">
                    {oldestTasks.map((t) => (
                      <li
                        key={t.taskId}
                        className="p-2 rounded-lg bg-[#FFFDF8] border border-[#E6DAC6] flex items-center justify-between gap-2 text-xs"
                      >
                        <div className="min-w-0">
                          <div className="flex items-center gap-1.5">
                            <span className="font-mono-code font-bold text-[#5D4037]">{t.taskKey}</span>
                            <span className="text-[11px] px-1.5 py-0.5 rounded bg-[#EFE6D5] text-[#6B5848]">
                              {t.columnName}
                            </span>
                            {t.blocked && (
                              <span className="inline-flex items-center gap-0.5 text-[10px] font-semibold text-[#B91C1C] bg-[#FEF2F2] px-1.5 py-0.5 rounded">
                                <AlertTriangle className="w-2.5 h-2.5" aria-hidden="true" />
                                Blocked
                              </span>
                            )}
                          </div>
                          <p className="font-medium text-[#2C1E16] truncate mt-0.5">{t.title}</p>
                        </div>
                        <span
                          className={`font-mono-code font-bold shrink-0 ${
                            t.ageDays > 7 ? 'text-[#B91C1C]' : t.ageDays > 3 ? 'text-[#D97706]' : 'text-[#3F6212]'
                          }`}
                        >
                          {t.ageDays}d
                        </span>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          </>
        )}
      </div>
    </WoodyModal>
  )
}

function KpiTile({ label, value, accent }: { label: string; value: string; accent?: string }) {
  return (
    <div className="p-2.5 rounded-xl bg-[#FFFDF8] border border-[#E6DAC6] text-center">
      <p className="text-[11px] text-[#6B5848] font-medium">{label}</p>
      <p className={`text-base font-bold font-mono-code mt-0.5 ${accent ?? 'text-[#2C1E16]'}`}>{value}</p>
    </div>
  )
}
