import { useRef, useState } from 'react'
import {
  AlertCircle,
  Check,
  FileJson,
  FileSpreadsheet,
  ShieldAlert,
  Sparkles,
  Upload,
} from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { addTask } from '../../store/kancrewSlice'
import type { Priority } from '../../types/kancrew'
import { WoodyButton, WoodyModal } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  commitBoardImportApi,
  previewBoardImportApi,
  type ImportColumnMappingDto,
  type ImportCommitResponseDto,
  type ImportPreviewColumnDto,
  type ImportSourceType,
} from './boardApi'
import {
  buildImportCommitPayload,
  detectImportSourceFromFileName,
  hasSpreadsheetFormulaRisk,
  neutralizeSpreadsheetFormula,
  toEditableImportRow,
  validateEditableImportRow,
  validateImportUploadFile,
  type EditableImportRow,
} from './importHelpers'

interface ImportBoardModalProps {
  open: boolean
  projectId: string
  useLiveApi?: boolean
  assigneeOptions?: Array<{ userId?: string; username: string; fullName?: string }>
  onImported?: () => void
  onClose: () => void
}

const SAMPLE_TRELLO_PREVIEW_ROWS: EditableImportRow[] = [
  toEditableImportRow(
    {
      rowNumber: 1,
      title: '[Trello] Thiết kế màn hình Onboarding',
      columnName: 'To Do',
      priority: 'HIGH',
      dueDate: '2026-12-30T00:00:00Z',
      subtasks: [{ title: 'Tạo wireframe', completed: true }],
      valid: true,
      formulaSanitized: false,
      warnings: [],
    },
    0,
  ),
  toEditableImportRow(
    {
      rowNumber: 2,
      title: '[Trello] Cập nhật tài liệu API',
      columnName: 'Backlog',
      priority: 'LOW',
      subtasks: [],
      valid: true,
      formulaSanitized: false,
      warnings: ['Thiếu deadline'],
    },
    1,
  ),
]

export function ImportBoardModal({
  open,
  projectId,
  useLiveApi = false,
  assigneeOptions = [],
  onImported,
  onClose,
}: ImportBoardModalProps) {
  const dispatch = useDispatch()
  const toast = useToast()
  const fileInputRef = useRef<HTMLInputElement | null>(null)

  const reduxColumns = useSelector((s: RootState) =>
    s.kancrew.columns.filter((c) => c.projectId === projectId),
  )

  const [step, setStep] = useState<1 | 2 | 3>(1)
  const [sourceType, setSourceType] = useState<ImportSourceType>('TRELLO_JSON')
  const [selectedFile, setSelectedFile] = useState<File | null>(null)
  const [dragActive, setDragActive] = useState(false)
  const [uploading, setUploading] = useState(false)
  const [uploadProgress, setUploadProgress] = useState(0)
  const [uploadError, setUploadError] = useState<string | null>(null)

  const [detectedHeaders, setDetectedHeaders] = useState<string[]>([])
  const [mapping, setMapping] = useState<ImportColumnMappingDto>({})
  const [previewColumns, setPreviewColumns] = useState<ImportPreviewColumnDto[]>([])
  const [skippedArchivedCount, setSkippedArchivedCount] = useState(0)
  const [rows, setRows] = useState<EditableImportRow[]>([])

  const [committing, setCommitting] = useState(false)
  const [commitError, setCommitError] = useState<string | null>(null)
  const [commitResult, setCommitResult] = useState<ImportCommitResponseDto | null>(null)

  const columnSuggestions = Array.from(
    new Set([
      ...reduxColumns.map((c) => c.name),
      ...previewColumns.map((c) => c.name),
    ]),
  )

  const resetWizardState = () => {
    setStep(1)
    setSelectedFile(null)
    setDragActive(false)
    setUploading(false)
    setUploadProgress(0)
    setUploadError(null)
    setDetectedHeaders([])
    setMapping({})
    setPreviewColumns([])
    setSkippedArchivedCount(0)
    setRows([])
    setCommitting(false)
    setCommitError(null)
    setCommitResult(null)
  }

  const handleClose = () => {
    resetWizardState()
    onClose()
  }

  const runPreviewUpload = async (
    file: File,
    explicitType?: ImportSourceType,
    overrideMapping?: ImportColumnMappingDto,
  ) => {
    const inferredType = detectImportSourceFromFileName(file.name) ?? explicitType ?? sourceType
    const validationErr = validateImportUploadFile(file, inferredType)
    if (validationErr) {
      setUploadError(validationErr)
      return
    }

    setSourceType(inferredType)
    setSelectedFile(file)
    setUploadError(null)
    setCommitError(null)
    setUploading(true)
    setUploadProgress(15)

    try {
      if (useLiveApi) {
        const preview = await previewBoardImportApi(projectId, file, {
          sourceType: inferredType,
          mapping: overrideMapping,
          onUploadProgress: (pct) => setUploadProgress(pct),
        })
        setUploadProgress(100)
        setDetectedHeaders(preview.detectedHeaders ?? [])
        setMapping(preview.appliedMapping ?? {})
        setPreviewColumns(preview.columns ?? [])
        setSkippedArchivedCount(preview.skippedArchivedCount ?? 0)
        setRows(preview.rows.map((r, i) => toEditableImportRow(r, i)))
        setStep(2)
      } else {
        setUploadProgress(100)
        setRows(SAMPLE_TRELLO_PREVIEW_ROWS)
        setPreviewColumns([
          { name: 'To Do', existsInProject: true, doneColumn: false, taskCount: 1 },
          { name: 'Backlog', existsInProject: true, doneColumn: false, taskCount: 1 },
        ])
        setStep(2)
      }
    } catch (err) {
      const apiErr = extractApiError(err)
      setUploadError(apiErr.message || 'Không thể đọc và phân tích file import.')
      setUploadProgress(0)
    } finally {
      setUploading(false)
    }
  }

  const handleFileInputChange = (files: FileList | null) => {
    if (!files || files.length === 0) return
    void runPreviewUpload(files[0])
  }

  const handleDropFile = (e: React.DragEvent<HTMLDivElement>) => {
    e.preventDefault()
    setDragActive(false)
    const dropped = e.dataTransfer.files?.[0]
    if (dropped) {
      void runPreviewUpload(dropped)
    }
  }

  const handleLoadOfflineDemo = (type: ImportSourceType) => {
    setSourceType(type)
    setUploadError(null)
    setRows(SAMPLE_TRELLO_PREVIEW_ROWS)
    setPreviewColumns([
      { name: 'To Do', existsInProject: true, doneColumn: false, taskCount: 1 },
      { name: 'Backlog', existsInProject: true, doneColumn: false, taskCount: 1 },
    ])
    setStep(2)
  }

  const updateRow = (rowId: string, patch: Partial<EditableImportRow>) => {
    setRows((prev) => prev.map((r) => (r.rowId === rowId ? { ...r, ...patch } : r)))
  }

  const handleCleanAllFormulas = () => {
    setRows((prev) =>
      prev.map((r) => ({
        ...r,
        title: neutralizeSpreadsheetFormula(r.title),
        columnName: neutralizeSpreadsheetFormula(r.columnName),
        description: neutralizeSpreadsheetFormula(r.description),
        formulaSanitized: true,
      })),
    )
  }

  const handleUncheckInvalidRows = () => {
    setRows((prev) =>
      prev.map((r) => {
        const check = validateEditableImportRow(r)
        return check.valid ? r : { ...r, included: false }
      }),
    )
  }

  const rowEvaluations = rows.map((r) => ({
    row: r,
    validation: validateEditableImportRow(r),
  }))

  const includedEvaluations = rowEvaluations.filter((item) => item.row.included)
  const invalidSelectedCount = includedEvaluations.filter((item) => !item.validation.valid).length
  const totalInvalidCount = rowEvaluations.filter((item) => !item.validation.valid).length
  const warningRowCount = rowEvaluations.filter(
    (item) => item.row.serverWarnings.length > 0 && item.validation.valid,
  ).length

  const handleCommit = async () => {
    if (includedEvaluations.length === 0 || invalidSelectedCount > 0) return

    if (!useLiveApi) {
      includedEvaluations.forEach(({ row }) => {
        const matchedCol =
          reduxColumns.find((c) => c.name.toLowerCase() === row.columnName.trim().toLowerCase()) ??
          reduxColumns[0]
        if (matchedCol) {
          dispatch(
            addTask({
              projectId,
              columnId: matchedCol.id,
              title: row.title.trim(),
              priority: row.priority,
              dueDate: row.dueDateInput ? `${row.dueDateInput}T00:00:00.000Z` : null,
            }),
          )
        }
      })
      setCommitResult({
        projectId,
        sourceType,
        columnsCreated: 0,
        tasksCreated: includedEvaluations.length,
        subtasksCreated: 0,
        createdTaskKeys: [],
      })
      setStep(3)
      return
    }

    setCommitting(true)
    setCommitError(null)
    try {
      const payload = buildImportCommitPayload(sourceType, previewColumns, rows)
      const res = await commitBoardImportApi(projectId, payload)
      setCommitResult(res)
      setStep(3)
      toast.success(`Đã import thành công ${res.tasksCreated} tasks vào bảng!`)
      onImported?.()
    } catch (err) {
      const apiErr = extractApiError(err)
      const msg = apiErr.message || 'Commit import thất bại. Giao dịch đã được rollback an toàn.'
      setCommitError(msg)
      toast.error(msg)
    } finally {
      setCommitting(false)
    }
  }

  return (
    <WoodyModal
      open={open}
      onClose={handleClose}
      title="Import Kanban Board (Wizard 3 bước)"
      subtitle="Upload Trello Export (.json) hoặc bảng tính (.csv / .xlsx), chỉnh sửa inline lỗi trước khi Commit"
      maxWidth="max-w-5xl"
    >
      {/* Stepper */}
      <div className="flex items-center gap-2 mb-5 text-xs font-semibold">
        {[
          { num: 1, label: '1. Chọn nguồn & Upload' },
          { num: 2, label: '2. Mapping & Sửa Inline Preview' },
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
          {/* Source Selector */}
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-3">
            {[
              {
                type: 'TRELLO_JSON' as const,
                title: 'Trello Export (.json)',
                desc: 'Tự động map lists, cards, checklists & due date.',
                icon: FileJson,
                accent: 'text-[#D97706]',
              },
              {
                type: 'CSV' as const,
                title: 'CSV (.csv)',
                desc: 'Hỗ trợ UTF-8 BOM, dấu phẩy hoặc chấm phẩy.',
                icon: FileSpreadsheet,
                accent: 'text-[#3F6212]',
              },
              {
                type: 'XLSX' as const,
                title: 'Excel (.xlsx)',
                desc: 'Đọc sheet đầu tiên và chống công thức độc hại.',
                icon: FileSpreadsheet,
                accent: 'text-[#5D4037]',
              },
            ].map((item) => {
              const Icon = item.icon
              const selected = sourceType === item.type
              return (
                <button
                  key={item.type}
                  type="button"
                  onClick={() => {
                    setSourceType(item.type)
                    setUploadError(null)
                  }}
                  className={`p-3.5 rounded-xl border text-left space-y-1 cursor-pointer transition-colors ${
                    selected
                      ? 'bg-[#FEF3C7]/60 border-[#D97706] ring-1 ring-[#D97706]'
                      : 'bg-[#FAF5EB] hover:bg-[#EFE6D5] border-[#CBB697]'
                  }`}
                >
                  <Icon className={`w-5 h-5 ${item.accent}`} aria-hidden="true" />
                  <p className="text-xs font-bold text-[#2C1E16]">{item.title}</p>
                  <p className="text-[11px] text-[#6B5848]">{item.desc}</p>
                </button>
              )
            })}
          </div>

          {/* Real File Drag & Drop Zone */}
          <div
            onDragOver={(e) => {
              e.preventDefault()
              setDragActive(true)
            }}
            onDragLeave={() => setDragActive(false)}
            onDrop={handleDropFile}
            className={`p-7 rounded-xl border-2 border-dashed text-center space-y-3 transition-colors ${
              dragActive
                ? 'bg-[#FEF3C7]/70 border-[#D97706]'
                : 'bg-[#FFFDF8] border-[#CBB697]'
            }`}
          >
            <Upload className="w-8 h-8 mx-auto text-[#D97706]" aria-hidden="true" />
            <div className="space-y-1">
              <p className="text-sm font-bold text-[#2C1E16]">
                Kéo thả file .json, .csv hoặc .xlsx vào đây
              </p>
              <p className="text-xs text-[#6B5848]">
                Dung lượng tối đa 5MB · Tự kiểm tra MIME type & vô hiệu hóa Formula Injection
              </p>
            </div>
            <input
              ref={fileInputRef}
              type="file"
              accept=".json,.csv,.xlsx"
              aria-label="Chọn file import (.json, .csv, .xlsx)"
              className="sr-only"
              onChange={(e) => handleFileInputChange(e.target.files)}
            />
            <div className="flex flex-wrap items-center justify-center gap-2">
              <WoodyButton
                type="button"
                variant="primary"
                onClick={() => fileInputRef.current?.click()}
                disabled={uploading}
              >
                Chọn file từ máy tính
              </WoodyButton>
              {!useLiveApi && (
                <WoodyButton
                  type="button"
                  variant="secondary"
                  onClick={() => handleLoadOfflineDemo(sourceType)}
                >
                  Nạp dữ liệu mẫu (Offline Demo)
                </WoodyButton>
              )}
            </div>
          </div>

          {uploading && (
            <div className="space-y-1.5">
              <div className="flex justify-between text-xs text-[#5D4037] font-medium">
                <span>Đang tải lên & phân tích {selectedFile?.name}...</span>
                <span className="font-mono-code">{uploadProgress}%</span>
              </div>
              <div
                className="h-2.5 rounded-full bg-[#E6DAC6] overflow-hidden"
                role="progressbar"
                aria-valuenow={uploadProgress}
                aria-valuemin={0}
                aria-valuemax={100}
              >
                <div
                  className="h-full bg-[#D97706] transition-all"
                  style={{ width: `${uploadProgress}%` }}
                />
              </div>
            </div>
          )}

          {uploadError && (
            <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] flex items-center gap-2" role="alert">
              <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
              <span>{uploadError}</span>
            </div>
          )}
        </div>
      )}

      {step === 2 && (
        <div className="space-y-4">
          {/* Dynamic Mapping Controls for CSV/XLSX */}
          {detectedHeaders.length > 0 && (
            <div className="p-3 rounded-xl bg-[#EFE6D5]/80 border border-[#CBB697] space-y-2.5">
              <div className="flex flex-wrap items-center justify-between gap-2">
                <span className="text-xs font-bold text-[#2C1E16]">
                  Ánh xạ cột bảng tính ({selectedFile?.name})
                </span>
                {selectedFile && (
                  <WoodyButton
                    type="button"
                    size="sm"
                    variant="secondary"
                    disabled={uploading}
                    onClick={() => void runPreviewUpload(selectedFile, sourceType, mapping)}
                  >
                    Áp dụng lại Mapping
                  </WoodyButton>
                )}
              </div>
              <div className="grid grid-cols-2 sm:grid-cols-4 lg:grid-cols-7 gap-2 text-[11px]">
                {(
                  [
                    ['titleColumn', 'Tiêu đề *'],
                    ['columnColumn', 'Cột trạng thái'],
                    ['priorityColumn', 'Ưu tiên'],
                    ['dueDateColumn', 'Hạn chót'],
                    ['estimateHoursColumn', 'Estimate (h)'],
                    ['assigneeColumn', 'Assignee'],
                    ['descriptionColumn', 'Mô tả'],
                  ] as const
                ).map(([key, label]) => (
                  <div key={key}>
                    <label className="block font-semibold text-[#6B5848] mb-0.5">{label}</label>
                    <select
                      aria-label={`Mapping ${label}`}
                      value={mapping[key] ?? ''}
                      onChange={(e) =>
                        setMapping((prev) => ({
                          ...prev,
                          [key]: e.target.value || null,
                        }))
                      }
                      className="w-full px-2 py-1 rounded-md bg-[#FFFDF8] border border-[#CBB697] text-[11px]"
                    >
                      <option value="">-- Tự động / Bỏ qua --</option>
                      {detectedHeaders.map((h) => (
                        <option key={h} value={h}>
                          {h}
                        </option>
                      ))}
                    </select>
                  </div>
                ))}
              </div>
            </div>
          )}

          {/* Status Summary & Quick Fix Toolbar */}
          <div className="flex flex-wrap items-center justify-between gap-2 text-xs">
            <div className="flex flex-wrap items-center gap-2">
              <span className="px-2 py-1 rounded-md bg-[#EFE6D5] border border-[#CBB697] font-medium">
                Nguồn: <strong>{sourceType}</strong> · Đã chọn{' '}
                <strong>{includedEvaluations.length}</strong>/{rows.length} dòng
              </span>
              {warningRowCount > 0 && (
                <span className="px-2 py-1 rounded-md bg-[#FEF3C7] text-[#B45309] font-semibold">
                  {warningRowCount} dòng có cảnh báo
                </span>
              )}
              {totalInvalidCount > 0 && (
                <span className="px-2 py-1 rounded-md bg-[#FEE2E2] text-[#B91C1C] font-semibold">
                  {totalInvalidCount} dòng lỗi cần sửa hoặc bỏ chọn
                </span>
              )}
              {skippedArchivedCount > 0 && (
                <span className="px-2 py-1 rounded-md bg-[#E6DAC6] text-[#5D4037]">
                  Đã bỏ qua {skippedArchivedCount} card lưu trữ
                </span>
              )}
            </div>

            <div className="flex items-center gap-2">
              {rows.some((r) => hasSpreadsheetFormulaRisk(r.title) || hasSpreadsheetFormulaRisk(r.columnName)) && (
                <WoodyButton type="button" size="sm" variant="secondary" onClick={handleCleanAllFormulas}>
                  <Sparkles className="w-3.5 h-3.5 text-[#D97706]" aria-hidden="true" />
                  Làm sạch công thức
                </WoodyButton>
              )}
              {invalidSelectedCount > 0 && (
                <WoodyButton type="button" size="sm" variant="secondary" onClick={handleUncheckInvalidRows}>
                  Bỏ chọn dòng lỗi
                </WoodyButton>
              )}
            </div>
          </div>

          {/* Inline Editable Table */}
          <div className="overflow-x-auto max-h-96 border border-[#CBB697] rounded-xl wood-scroll">
            <datalist id="import-column-suggestions">
              {columnSuggestions.map((name) => (
                <option key={name} value={name} />
              ))}
            </datalist>
            <table className="w-full text-left text-xs border-collapse">
              <thead className="bg-[#EFE6D5] text-[#2C1E16] border-b border-[#CBB697] sticky top-0 z-10">
                <tr>
                  <th className="p-2 w-8 text-center">Chọn</th>
                  <th className="p-2 min-w-[210px]">Tiêu đề Task *</th>
                  <th className="p-2 min-w-[125px]">Cột đích *</th>
                  <th className="p-2 min-w-[100px]">Ưu tiên</th>
                  <th className="p-2 min-w-[130px]">Hạn chót</th>
                  <th className="p-2 min-w-[120px]">Assignee</th>
                  <th className="p-2 min-w-[180px]">Trạng thái & Sửa lỗi</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-[#E6DAC6] bg-[#FFFDF8]">
                {rowEvaluations.map(({ row, validation }) => {
                  const hasErrors = !validation.valid
                  return (
                    <tr
                      key={row.rowId}
                      className={!row.included ? 'opacity-50 bg-[#FAF5EB]' : hasErrors ? 'bg-[#FEF2F2]/60' : undefined}
                    >
                      <td className="p-2 text-center align-top">
                        <input
                          type="checkbox"
                          aria-label={`Chọn dòng ${row.rowNumber}`}
                          checked={row.included}
                          onChange={(e) => updateRow(row.rowId, { included: e.target.checked })}
                          className="accent-[#3F6212] mt-1.5"
                        />
                      </td>
                      <td className="p-2 align-top space-y-1">
                        <input
                          type="text"
                          aria-label={`Tiêu đề dòng ${row.rowNumber}`}
                          value={row.title}
                          maxLength={255}
                          onChange={(e) => updateRow(row.rowId, { title: e.target.value })}
                          placeholder="Nhập tiêu đề task..."
                          className={`w-full px-2 py-1 rounded border text-xs bg-white ${
                            hasErrors && (!row.title.trim() || hasSpreadsheetFormulaRisk(row.title))
                              ? 'border-[#B91C1C]'
                              : 'border-[#CBB697]'
                          }`}
                        />
                        {row.subtasks.length > 0 && (
                          <span className="inline-block text-[10px] px-1.5 py-0.5 rounded bg-[#EFE6D5] text-[#5D4037]">
                            {row.subtasks.length} subtasks kèm theo
                          </span>
                        )}
                      </td>
                      <td className="p-2 align-top">
                        <input
                          type="text"
                          list="import-column-suggestions"
                          aria-label={`Cột dòng ${row.rowNumber}`}
                          value={row.columnName}
                          maxLength={80}
                          onChange={(e) => updateRow(row.rowId, { columnName: e.target.value })}
                          className="w-full px-2 py-1 rounded border border-[#CBB697] text-xs bg-white"
                        />
                      </td>
                      <td className="p-2 align-top">
                        <select
                          aria-label={`Ưu tiên dòng ${row.rowNumber}`}
                          value={row.priority}
                          onChange={(e) => updateRow(row.rowId, { priority: e.target.value as Priority })}
                          className="w-full px-1.5 py-1 rounded border border-[#CBB697] text-xs bg-white font-mono-code"
                        >
                          <option value="LOW">LOW</option>
                          <option value="MEDIUM">MEDIUM</option>
                          <option value="HIGH">HIGH</option>
                          <option value="URGENT">URGENT</option>
                        </select>
                      </td>
                      <td className="p-2 align-top">
                        <input
                          type="date"
                          aria-label={`Hạn chót dòng ${row.rowNumber}`}
                          value={row.dueDateInput}
                          onChange={(e) => updateRow(row.rowId, { dueDateInput: e.target.value })}
                          className="w-full px-1.5 py-1 rounded border border-[#CBB697] text-xs bg-white"
                        />
                      </td>
                      <td className="p-2 align-top">
                        <select
                          aria-label={`Người thực hiện dòng ${row.rowNumber}`}
                          value={row.assigneeUsername}
                          onChange={(e) => updateRow(row.rowId, { assigneeUsername: e.target.value })}
                          className="w-full px-1.5 py-1 rounded border border-[#CBB697] text-xs bg-white"
                        >
                          <option value="">-- Chưa gán --</option>
                          {assigneeOptions.map((m) => (
                            <option key={m.userId} value={m.username}>
                              @{m.username}
                            </option>
                          ))}
                        </select>
                      </td>
                      <td className="p-2 align-top space-y-1 text-[11px]">
                        {validation.errors.map((errMsg, idx) => (
                          <div key={idx} className="flex items-start gap-1 text-[#B91C1C] font-medium">
                            <ShieldAlert className="w-3.5 h-3.5 shrink-0 mt-0.5" aria-hidden="true" />
                            <span>{errMsg}</span>
                          </div>
                        ))}
                        {row.serverWarnings.map((warn, idx) => (
                          <div key={idx} className="flex items-start gap-1 text-[#B45309]">
                            <AlertCircle className="w-3.5 h-3.5 shrink-0 mt-0.5" aria-hidden="true" />
                            <span>{warn}</span>
                          </div>
                        ))}
                        {!hasErrors && row.serverWarnings.length === 0 && (
                          <span className="inline-flex items-center gap-1 text-[#3F6212] font-medium">
                            <Check className="w-3.5 h-3.5" aria-hidden="true" />
                            Sẵn sàng commit
                          </span>
                        )}
                      </td>
                    </tr>
                  )
                })}
              </tbody>
            </table>
          </div>

          {commitError && (
            <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C]" role="alert">
              {commitError}
            </div>
          )}

          <div className="flex flex-wrap items-center justify-between gap-2 pt-1">
            <WoodyButton type="button" variant="secondary" onClick={() => setStep(1)} disabled={committing}>
              Quay lại chọn file
            </WoodyButton>
            <div className="flex items-center gap-3">
              {invalidSelectedCount > 0 && (
                <span className="text-xs text-[#B91C1C] font-medium">
                  Vui lòng sửa hoặc bỏ chọn {invalidSelectedCount} dòng lỗi trước khi Commit.
                </span>
              )}
              <WoodyButton
                type="button"
                variant="primary"
                onClick={() => void handleCommit()}
                disabled={committing || includedEvaluations.length === 0 || invalidSelectedCount > 0}
              >
                <Upload className="w-4 h-4" aria-hidden="true" />
                {committing
                  ? 'Đang Commit (@Transactional)...'
                  : `Commit ${includedEvaluations.length} Tasks vào Board`}
              </WoodyButton>
            </div>
          </div>
        </div>
      )}

      {step === 3 && (
        <div className="p-6 text-center space-y-4">
          <div className="w-12 h-12 rounded-full bg-[#ECFCCB] text-[#3F6212] flex items-center justify-center mx-auto">
            <Check className="w-6 h-6" aria-hidden="true" />
          </div>
          <div className="space-y-1">
            <p className="text-base font-bold text-[#2C1E16]">Import thành công!</p>
            <p className="text-xs text-[#6B5848]">
              Đã tạo mới{' '}
              <strong>{commitResult?.columnsCreated ?? 0}</strong> cột,{' '}
              <strong>{commitResult?.tasksCreated ?? includedEvaluations.length}</strong> tasks và{' '}
              <strong>{commitResult?.subtasksCreated ?? 0}</strong> subtasks trong 1 transaction.
            </p>
            {commitResult && commitResult.createdTaskKeys.length > 0 && (
              <div className="flex flex-wrap justify-center gap-1 pt-2">
                {commitResult.createdTaskKeys.slice(0, 12).map((key) => (
                  <span
                    key={key}
                    className="px-2 py-0.5 rounded bg-[#EFE6D5] border border-[#CBB697] font-mono-code text-[11px] font-bold text-[#5D4037]"
                  >
                    {key}
                  </span>
                ))}
                {commitResult.createdTaskKeys.length > 12 && (
                  <span className="text-[11px] text-[#6B5848]">
                    +{commitResult.createdTaskKeys.length - 12} mã khác
                  </span>
                )}
              </div>
            )}
          </div>
          <WoodyButton type="button" variant="primary" onClick={handleClose}>
            Xem trên Kanban Board
          </WoodyButton>
        </div>
      )}
    </WoodyModal>
  )
}
