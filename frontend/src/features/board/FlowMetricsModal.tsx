import { BarChart3 } from 'lucide-react'
import { MOCK_COLUMN_CYCLE_TIME, MOCK_FLOW_THROUGHPUT } from '../../data/mockData'
import { WoodyModal } from '../../components/ui/WoodyPrimitives'

export function FlowMetricsModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const maxThroughput = Math.max(...MOCK_FLOW_THROUGHPUT.flatMap((p) => [p.completed, p.created]), 1)
  const maxDays = Math.max(...MOCK_COLUMN_CYCLE_TIME.map((c) => c.avgDays), 1)

  return (
    <WoodyModal
      open={open}
      onClose={onClose}
      title="Flow Metrics — Throughput & Cycle Time"
      subtitle="Đo lường hiệu suất luồng công việc Kanban theo tuần và thời gian lưu trú trung bình tại từng cột"
      maxWidth="max-w-3xl"
    >
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        {/* Throughput */}
        <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-4">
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

          <div className="space-y-3">
            {MOCK_FLOW_THROUGHPUT.map((pt) => (
              <div key={pt.week} className="space-y-1">
                <div className="flex justify-between text-xs font-medium text-[#2C1E16]">
                  <span>{pt.week}</span>
                  <span className="font-mono-code text-[#6B5848]">
                    {pt.completed} xong / {pt.created} mới
                  </span>
                </div>
                <div className="space-y-1">
                  <div className="h-2.5 rounded-full bg-[#E6DAC6] overflow-hidden">
                    <div
                      className="h-full bg-[#3F6212] rounded-full"
                      style={{ width: `${(pt.completed / maxThroughput) * 100}%` }}
                    />
                  </div>
                  <div className="h-2 rounded-full bg-[#E6DAC6] overflow-hidden">
                    <div
                      className="h-full bg-[#D97706] rounded-full"
                      style={{ width: `${(pt.created / maxThroughput) * 100}%` }}
                    />
                  </div>
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Column Cycle Time */}
        <div className="p-4 rounded-xl bg-[#EFE6D5]/70 border border-[#CBB697] space-y-4">
          <h3 className="text-sm font-bold text-[#2C1E16]">Cycle Time trung bình theo cột (ngày)</h3>
          <div className="space-y-3">
            {MOCK_COLUMN_CYCLE_TIME.map((col) => (
              <div key={col.columnName} className="space-y-1">
                <div className="flex justify-between text-xs font-medium text-[#2C1E16]">
                  <span>{col.columnName}</span>
                  <span className="font-mono-code font-bold text-[#5D4037]">{col.avgDays} ngày</span>
                </div>
                <div className="h-3 rounded-full bg-[#E6DAC6] overflow-hidden">
                  <div
                    className={`h-full rounded-full ${
                      col.avgDays > 3 ? 'bg-[#B91C1C]' : 'bg-[#5D4037]'
                    }`}
                    style={{ width: `${(col.avgDays / maxDays) * 100}%` }}
                  />
                </div>
              </div>
            ))}
          </div>
          <p className="text-[11px] text-[#6B5848]">
            Gợi ý: Cột <strong>Doing</strong> có thời gian lưu trú cao nhất (3.9 ngày) — nên siết WIP Limit để giảm tắc nghẽn.
          </p>
        </div>
      </div>
    </WoodyModal>
  )
}
