import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  MAX_IMPORT_FILE_SIZE_BYTES,
  buildImportCommitPayload,
  detectImportSourceFromFileName,
  hasSpreadsheetFormulaRisk,
  neutralizeSpreadsheetFormula,
  toEditableImportRow,
  validateEditableImportRow,
  validateImportUploadFile,
  validateMetricsDateRange,
} from '../src/features/board/importHelpers.ts'

describe('importHelpers file validation & formula guard (M4.3)', () => {
  it('validates extension, size limit (5MB), and sourceType mismatch cleanly', () => {
    assert.equal(detectImportSourceFromFileName('Trello_Export.JSON'), 'TRELLO_JSON')
    assert.equal(detectImportSourceFromFileName('tasks.csv'), 'CSV')
    assert.equal(detectImportSourceFromFileName('plan.xlsx'), 'XLSX')
    assert.equal(detectImportSourceFromFileName('macros.xlsm'), null)

    assert.equal(validateImportUploadFile({ name: 'board.json', size: 1024 }, 'TRELLO_JSON'), null)
    assert.match(validateImportUploadFile({ name: 'empty.csv', size: 0 }) ?? '', /trống/)
    assert.match(
      validateImportUploadFile({ name: 'huge.xlsx', size: MAX_IMPORT_FILE_SIZE_BYTES + 1 }) ?? '',
      /5MB/,
    )
    assert.match(validateImportUploadFile({ name: 'bad.exe', size: 500 }) ?? '', /hỗ trợ/)
    assert.match(
      validateImportUploadFile({ name: 'board.csv', size: 120 }, 'TRELLO_JSON') ?? '',
      /không khớp/,
    )
  })

  it('detects and neutralizes spreadsheet formula injection triggers', () => {
    assert.equal(hasSpreadsheetFormulaRisk('=CMD|calc'), true)
    assert.equal(hasSpreadsheetFormulaRisk('  +1+1'), true)
    assert.equal(hasSpreadsheetFormulaRisk('@SUM(A1:A2)'), true)
    assert.equal(hasSpreadsheetFormulaRisk('Build Kanban'), false)

    assert.equal(neutralizeSpreadsheetFormula('=+-@HYPERLINK("evil")'), 'HYPERLINK("evil")')
    assert.equal(neutralizeSpreadsheetFormula('  Normal Task  '), 'Normal Task')
  })

  it('validates inline editable rows and builds transactional commit payload', () => {
    const editable = toEditableImportRow(
      {
        rowNumber: 2,
        title: '=Dangerous',
        columnName: 'Doing',
        description: '=SUM(1,1)',
        priority: 'HIGH',
        dueDate: '2026-12-30T00:00:00Z',
        estimateHours: 4,
        assigneeUsername: 'minhanh',
        subtasks: [{ title: '+Subtask 1', completed: true }],
        valid: true,
        formulaSanitized: false,
        warnings: [],
      },
      0,
    )

    const invalidCheck = validateEditableImportRow(editable)
    assert.equal(invalidCheck.valid, false)
    assert.match(invalidCheck.errors[0], /công thức/)

    editable.title = neutralizeSpreadsheetFormula(editable.title)
    const validCheck = validateEditableImportRow(editable)
    assert.equal(validCheck.valid, true)

    const payload = buildImportCommitPayload(
      'CSV',
      [{ name: 'Doing', existsInProject: true, doneColumn: false, taskCount: 1 }],
      [editable],
    )
    assert.equal(payload.tasks.length, 1)
    assert.equal(payload.tasks[0].title, 'Dangerous')
    assert.equal(payload.tasks[0].description, 'SUM(1,1)')
    assert.equal(payload.tasks[0].subtasks[0].title, 'Subtask 1')
    assert.equal(payload.tasks[0].dueDate, '2026-12-30T00:00:00.000Z')
  })

  it('validates Flow Metrics date range boundaries matching backend', () => {
    assert.equal(validateMetricsDateRange('2026-11-01', '2026-12-24'), null)
    assert.match(validateMetricsDateRange('2026-12-25', '2026-12-20') ?? '', /không được sau/)
    assert.match(validateMetricsDateRange('2025-01-01', '2026-12-24') ?? '', /366 ngày/)
  })
})
