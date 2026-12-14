import { useState } from 'react'
import { AlertCircle, Check, FileSpreadsheet, FileJson, Upload } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addTask } from '../../store/kancrewSlice'
import type { Priority } from '../../types/kancrew'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'

interface ImportPreviewRow {
  title: string
  columnName: string
  priority: Priority
  dueDate?: string
  warning?: string
}

const SAMPLE_TRELLO_ROWS: ImportPreviewRow[] = [
  { title: '[Trello] Thiết kế màn hình Onboarding', columnName: 'To Do', priority: 'HIGH', dueDate: '2026-12-18' },
  { title: '[Trello] Tối ưu truy vấn bảng tasks', columnName: 'Doing', priority: 'URGENT', dueDate: '2026-12-15' },
  { title: '[Trello] Cập nhật tài liệu API', columnName: 'Backlog', priority: 'LOW', warning: 'Thiếu deadline' },
]

export function ImportBoardModal({
  open,
  projectId,
  onClose,
}: {
  open: boolean
  projectId: string
  onClose: () => void
}) {
  const dispatch = useDispatch()
  const columns = useSelector((s: RootState) =>
    s.kancrew.columns.filter((c) => c.projectId === projectId),
  )

  const [step, setStep] = useState<1 | 2 | 3>(1)
  const [sourceType, setSourceType] = useState<'TRELLO_JSON' | 'CSV_XLSX'>('TRELLO_JSON')
  const [rows, setRows] = useState<ImportPreviewRow[]>(SAMPLE_TRELLO_ROWS)

  const handleLoadSample = (type: 'TRELLO_JSON' | 'CSV_XLSX') => {
    setSourceType(type)
    setRows(
      type === 'TRELLO_JSON'
        ? SAMPLE_TRELLO_ROWS
        : [
            { title: '[Excel] Khảo sát người dùng mục tiêu', columnName: 'Backlog', priority: 'MEDIUM' },
            { title: '[Excel] Chuẩn bị kịch bản UAT', columnName: 'To Do', priority: 'HIGH', dueDate: '2026-12-20' },
          ],
    )
    setStep(2)
  }

  const handleCommit = () => {
    rows.forEach((r) => {
      const matchedCol =
        columns.find((c) => c.name.toLowerCase() === r.columnName.toLowerCase()) ?? columns[0]
      if (matchedCol) {
        dispatch(
          addTask({
            projectId,
            columnId: matchedCol.id,
            title: r.title,
            priority: r.priority,
            dueDate: r.dueDate ? new Date(r.dueDate).toISOString() : null,
          }),
        )
      }
    })
    setStep(3)
  }

  const handleClose = () => {
    setStep(1)
    onClose()
  }

  return (
    <WoodyModal
      open={open}
      onClose={handleClose}
      title="Import Kanban Board (Wizard 3 bước)"
      subtitle="Hỗ trợ Trello Export (.json) và Bảng tính (.csv / .xlsx)"
      maxWidth="max-w-3xl"
    >
      {/* Stepper */}
      <div className="flex items-center gap-2 mb-5 text-xs font-semibold">
        {[
          { num: 1, label: '1. Chọn nguồn & Upload' },
          { num: 2, label: '2. Mapping & HITL Preview' },
          { num: 3, label: '3. Hoàn tất Commit' },
        ].map((s) => (
          <div
            key={s.num}
            className={`flex-1 py-2 px-3 rounded-lg text-center border ${
              step === s.num
                ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                : step > s.num
                  ? 'bg-[#ECFCCB] text-[#3F6212] border-[#84CC16]/40'
                  : 'bg-[#EFE6D5] text-[#6B5848] border-[#CBB697]'
            }`}
          >
            {s.label}
          </div>
        ))}
      </div>

      {step === 1 && (
        <div className="space-y-4">
          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <button
              type="button"
              onClick={() => handleLoadSample('TRELLO_JSON')}
              className="p-5 rounded-xl bg-[#FAF5EB] hover:bg-[#EFE6D5] border-2 border-dashed border-[#CBB697] text-left space-y-2 cursor-pointer transition-colors"
            >
              <FileJson className="w-7 h-7 text-[#D97706]" aria-hidden="true" />
              <p className="text-sm font-bold text-[#2C1E16]">Trello Export (.json)</p>
              <p className="text-xs text-[#6B5848]">
                Tự động map lists → Cột, cards → Tasks, checklists → Subtasks. (Click để nạp mẫu demo)
              </p>
            </button>

            <button
              type="button"
              onClick={() => handleLoadSample('CSV_XLSX')}
              className="p-5 rounded-xl bg-[#FAF5EB] hover:bg-[#EFE6D5] border-2 border-dashed border-[#CBB697] text-left space-y-2 cursor-pointer transition-colors"
            >
              <FileSpreadsheet className="w-7 h-7 text-[#3F6212]" aria-hidden="true" />
              <p className="text-sm font-bold text-[#2C1E16]">CSV / Excel (.csv, .xlsx)</p>
              <p className="text-xs text-[#6B5848]">
                Chọn ánh xạ cột từ file quản lý dự án. (Click để nạp mẫu demo)
              </p>
            </button>
          </div>
        </div>
      )}

      {step === 2 && (
        <div className="space-y-4">
          <div className="flex items-center justify-between text-xs text-[#6B5848]">
            <span>
              Nguồn: <strong>{sourceType}</strong> · Tìm thấy <strong>{rows.length}</strong> thẻ hợp lệ
            </span>
          </div>

          <div className="overflow-x-auto border border-[#CBB697] rounded-xl">
            <table className="w-full text-left text-xs">
              <thead className="bg-[#EFE6D5] text-[#2C1E16] border-b border-[#CBB697]">
                <tr>
                  <th className="p-2.5">Tên Task</th>
                  <th className="p-2.5">Cột đích</th>
                  <th className="p-2.5">Ưu tiên</th>
                  <th className="p-2.5">Cảnh báo</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E6DAC6] bg-[#FFFDF8]">
                {rows.map((r, i) => (
                  <tr key={i}>
                    <td className="p-2.5 font-medium text-[#2C1E16]">{r.title}</td>
                    <td className="p-2.5">{r.columnName}</td>
                    <td className="p-2.5 font-mono-code">{r.priority}</td>
                    <td className="p-2.5">
                      {r.warning ? (
                        <span className="inline-flex items-center gap-1 text-[#B45309]">
                          <AlertCircle className="w-3.5 h-3.5" aria-hidden="true" />
                          {r.warning}
                        </span>
                      ) : (
                        <span className="text-[#3F6212]">Hợp lệ</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <div className="flex justify-between">
            <WoodyButton variant="secondary" onClick={() => setStep(1)}>
              Quay lại
            </WoodyButton>
            <WoodyButton variant="primary" onClick={handleCommit}>
              <Upload className="w-4 h-4" aria-hidden="true" />
              Import {rows.length} Tasks vào Board
            </WoodyButton>
          </div>
        </div>
      )}

      {step === 3 && (
        <div className="p-6 text-center space-y-4">
          <div className="w-12 h-12 rounded-full bg-[#ECFCCB] text-[#3F6212] flex items-center justify-center mx-auto">
            <Check className="w-6 h-6" aria-hidden="true" />
          </div>
          <div>
            <p className="text-base font-bold text-[#2C1E16]">Import thành công!</p>
            <p className="text-xs text-[#6B5848] mt-1">
              Đã thêm {rows.length} tasks mới vào bảng Kanban của bạn.
            </p>
          </div>
          <WoodyButton variant="primary" onClick={handleClose}>
            Xem trên Kanban Board
          </WoodyButton>
        </div>
      )}
    </WoodyModal>
  )
}
