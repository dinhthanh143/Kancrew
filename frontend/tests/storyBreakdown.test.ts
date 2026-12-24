import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  buildBreakdownConfirmPayload,
  createManualBreakdownDraft,
  validateBreakdownDraft,
  validateBreakdownGenerateInput,
  validateStoryCreationInput,
} from '../src/features/board/storyBreakdownHelpers.ts'

describe('storyBreakdownHelpers HITL preview & validation (M5.2)', () => {
  it('validates story/custom generation input and new User Story title', () => {
    assert.equal(validateBreakdownGenerateInput('story-1', '', ''), null)
    assert.equal(validateBreakdownGenerateInput('', 'Xây dựng Audit Log', ''), null)
    assert.match(validateBreakdownGenerateInput('', '   ', '   ') ?? '', /Vui lòng chọn User Story/)
    assert.match(validateStoryCreationInput('  ') ?? '', /bắt buộc/)
    assert.equal(validateStoryCreationInput('Thêm Story mới'), null)
  })

  it('validates editable HITL drafts including foreign columnId rejection and estimate bounds', () => {
    const validCols = new Set(['col-todo', 'col-doing'])
    const draft = createManualBreakdownDraft('col-todo', 1)

    assert.match(validateBreakdownDraft(draft, validCols) ?? '', /Thiếu tiêu đề/)

    draft.title = 'Viết test RBAC'
    assert.equal(validateBreakdownDraft(draft, validCols), null)

    draft.columnId = 'foreign-col'
    assert.match(validateBreakdownDraft(draft, validCols) ?? '', /cột đích hợp lệ/)

    draft.columnId = 'col-todo'
    draft.estimateHours = -1
    assert.match(validateBreakdownDraft(draft, validCols) ?? '', /Estimate giờ/)
  })

  it('builds clean confirm payload with only selected drafts', () => {
    const d1 = {
      ...createManualBreakdownDraft('col-todo', 1),
      title: '  Task 1  ',
      description: '  Chi tiết  ',
      selected: true,
    }
    const d2 = {
      ...createManualBreakdownDraft('col-todo', 2),
      title: 'Unselected Task',
      selected: false,
    }

    const payload = buildBreakdownConfirmPayload('story-uuid', [d1, d2])
    assert.equal(payload.storyId, 'story-uuid')
    assert.equal(payload.tasks.length, 1)
    assert.equal(payload.tasks[0].title, 'Task 1')
    assert.equal(payload.tasks[0].description, 'Chi tiết')
  })
})
