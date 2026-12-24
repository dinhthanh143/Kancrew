import type { Priority } from '../../types/kancrew'
import type {
  ImportCommitRequestDto,
  ImportPreviewColumnDto,
  ImportPreviewRowDto,
  ImportSourceType,
  ImportSubtaskDto,
} from './boardApi'

export const MAX_IMPORT_FILE_SIZE_BYTES = 5 * 1024 * 1024
export const MAX_IMPORT_ROWS = 500
export const MAX_TITLE_LENGTH = 255
export const MAX_COLUMN_NAME_LENGTH = 80

export interface EditableImportRow {
  rowId: string
  rowNumber: number
  included: boolean
  title: string
  columnName: string
  description: string
  priority: Priority
  dueDateInput: string
  estimateHoursInput: string
  assigneeUsername: string
  subtasks: ImportSubtaskDto[]
  serverWarnings: string[]
  formulaSanitized: boolean
}

export interface RowValidationResult {
  valid: boolean
  errors: string[]
}

const FORMULA_TRIGGER_CHARS = new Set(['=', '+', '-', '@', '\t', '\r', '\n'])

export function detectImportSourceFromFileName(fileName: string): ImportSourceType | null {
  const lower = fileName.trim().toLowerCase()
  if (lower.endsWith('.json')) return 'TRELLO_JSON'
  if (lower.endsWith('.csv')) return 'CSV'
  if (lower.endsWith('.xlsx')) return 'XLSX'
  return null
}

export function validateImportUploadFile(
  file: { name: string; size: number },
  expectedType?: ImportSourceType,
): string | null {
  if (!file || file.size <= 0) {
    return 'File tải lên không được để trống.'
  }
  if (file.size > MAX_IMPORT_FILE_SIZE_BYTES) {
    return 'Dung lượng file vượt quá giới hạn tối đa 5MB.'
  }
  const detected = detectImportSourceFromFileName(file.name)
  if (!detected) {
    return 'Chỉ hỗ trợ file Trello (.json), CSV (.csv) hoặc Excel (.xlsx).'
  }
  if (expectedType && detected !== expectedType) {
    return `Định dạng file (${detected}) không khớp nguồn đã chọn (${expectedType}).`
  }
  return null
}

export function hasSpreadsheetFormulaRisk(value: string | null | undefined): boolean {
  if (!value) return false
  const trimmed = value.trim()
  if (!trimmed) return false
  return FORMULA_TRIGGER_CHARS.has(trimmed[0])
}

export function neutralizeSpreadsheetFormula(value: string): string {
  const trimmed = value.trim()
  let idx = 0
  let stripped = false
  while (idx < trimmed.length) {
    const ch = trimmed[idx]
    if (FORMULA_TRIGGER_CHARS.has(ch) || (stripped && /\s/.test(ch))) {
      stripped = true
      idx++
    } else {
      break
    }
  }
  return trimmed.slice(idx).trim()
}

export function toEditableImportRow(row: ImportPreviewRowDto, index: number): EditableImportRow {
  let dueDateInput = ''
  if (row.dueDate) {
    const parsed = new Date(row.dueDate)
    if (!Number.isNaN(parsed.getTime())) {
      dueDateInput = parsed.toISOString().slice(0, 10)
    }
  }
  return {
    rowId: `row-${row.rowNumber}-${index}`,
    rowNumber: row.rowNumber,
    included: true,
    title: row.title ?? '',
    columnName: row.columnName ?? 'Backlog',
    description: row.description ?? '',
    priority: row.priority ?? 'MEDIUM',
    dueDateInput,
    estimateHoursInput: row.estimateHours != null ? String(row.estimateHours) : '',
    assigneeUsername: row.assigneeUsername ?? '',
    subtasks: row.subtasks ?? [],
    serverWarnings: row.warnings ?? [],
    formulaSanitized: row.formulaSanitized,
  }
}

export function validateEditableImportRow(row: EditableImportRow): RowValidationResult {
  const errors: string[] = []
  const trimmedTitle = row.title.trim()
  if (!trimmedTitle) {
    errors.push('Thiếu tiêu đề task (bắt buộc).')
  } else if (trimmedTitle.length > MAX_TITLE_LENGTH) {
    errors.push(`Tiêu đề vượt quá ${MAX_TITLE_LENGTH} ký tự.`)
  } else if (hasSpreadsheetFormulaRisk(trimmedTitle)) {
    errors.push('Tiêu đề bắt đầu bằng ký tự công thức (=, +, -, @); cần làm sạch trước khi commit.')
  }

  const trimmedCol = row.columnName.trim()
  if (!trimmedCol) {
    errors.push('Thiếu cột đích.')
  } else if (trimmedCol.length > MAX_COLUMN_NAME_LENGTH) {
    errors.push(`Tên cột vượt quá ${MAX_COLUMN_NAME_LENGTH} ký tự.`)
  } else if (hasSpreadsheetFormulaRisk(trimmedCol)) {
    errors.push('Tên cột chứa ký tự công thức nguy hiểm.')
  }

  if (row.dueDateInput.trim()) {
    const isoDateMatch = /^\d{4}-\d{2}-\d{2}$/.test(row.dueDateInput.trim())
    const parsed = new Date(`${row.dueDateInput.trim()}T00:00:00Z`)
    if (!isoDateMatch || Number.isNaN(parsed.getTime())) {
      errors.push('Hạn chót phải có dạng YYYY-MM-DD.')
    }
  }

  if (row.estimateHoursInput.trim()) {
    const est = Number(row.estimateHoursInput.trim())
    if (Number.isNaN(est) || est < 0 || est > 999.99) {
      errors.push('Estimate hours phải từ 0 đến 999.99.')
    }
  }

  return { valid: errors.length === 0, errors }
}

export function validateMetricsDateRange(from: string, to: string): string | null {
  if (!from && !to) return null
  if (from && to) {
    const start = new Date(`${from}T00:00:00Z`)
    const end = new Date(`${to}T00:00:00Z`)
    if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
      return 'Định dạng ngày không hợp lệ.'
    }
    if (start.getTime() > end.getTime()) {
      return 'Ngày bắt đầu không được sau ngày kết thúc.'
    }
    const diffDays = (end.getTime() - start.getTime()) / 86_400_000
    if (diffDays > 366) {
      return 'Khoảng ngày thống kê tối đa 366 ngày.'
    }
  }
  return null
}

export function buildImportCommitPayload(
  sourceType: ImportSourceType,
  previewColumns: ImportPreviewColumnDto[],
  rows: EditableImportRow[],
): ImportCommitRequestDto {
  const includedRows = rows.filter((r) => r.included)
  const colMetaMap = new Map(
    previewColumns.map((c) => [c.name.toLowerCase(), c]),
  )

  const seenCols = new Set<string>()
  const columns = []
  for (const r of includedRows) {
    const cleanCol = neutralizeSpreadsheetFormula(r.columnName).slice(0, MAX_COLUMN_NAME_LENGTH)
    const key = cleanCol.toLowerCase()
    if (cleanCol && !seenCols.has(key)) {
      seenCols.add(key)
      const meta = colMetaMap.get(key)
      columns.push({
        name: cleanCol,
        wipLimit: null,
        isDoneColumn: meta ? meta.doneColumn : /^(done|completed|hoàn thành|hoàn tất)$/i.test(cleanCol),
      })
    }
  }

  const tasks = includedRows.map((r) => {
    const estRaw = r.estimateHoursInput.trim()
    const dueRaw = r.dueDateInput.trim()
    return {
      title: neutralizeSpreadsheetFormula(r.title).slice(0, MAX_TITLE_LENGTH),
      columnName: neutralizeSpreadsheetFormula(r.columnName).slice(0, MAX_COLUMN_NAME_LENGTH),
      description: r.description.trim() ? neutralizeSpreadsheetFormula(r.description) : null,
      priority: r.priority,
      dueDate: dueRaw ? `${dueRaw}T00:00:00.000Z` : null,
      estimateHours: estRaw ? Number(estRaw) : null,
      assigneeUsername: r.assigneeUsername.trim() ? r.assigneeUsername.trim().replace(/^@+/, '') : null,
      subtasks: r.subtasks.map((s) => ({
        title: neutralizeSpreadsheetFormula(s.title).slice(0, MAX_TITLE_LENGTH),
        completed: s.completed,
      })),
    }
  })

  return { sourceType, columns, tasks }
}
