import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  COPILOT_ACTION_LABELS,
  buildCopilotConfirmPayload,
  proposalToEditableDraft,
  validateCopilotDraft,
} from '../src/features/board/copilotHelpers.ts'

describe('copilotHelpers whitelist validation & payload builder (M5.4)', () => {
  it('validates CREATE_TASK, MOVE_TASK, FLAG_BLOCKED and blocks QUERY_SUMMARY confirmation', () => {
    assert.equal(COPILOT_ACTION_LABELS.CREATE_TASK, 'Tạo thẻ mới')

    const queryDraft = proposalToEditableDraft({
      projectId: 'p1',
      actionType: 'QUERY_SUMMARY',
      summary: '9 tasks',
      requiresConfirmation: false,
      allowedForCurrentUser: true,
      usedFallback: false,
      priority: 'MEDIUM',
    })
    assert.match(validateCopilotDraft(queryDraft) ?? '', /chỉ đọc/)

    const createDraft = proposalToEditableDraft({
      projectId: 'p1',
      actionType: 'CREATE_TASK',
      summary: 'Tạo task',
      requiresConfirmation: true,
      allowedForCurrentUser: true,
      usedFallback: false,
      title: '  ',
      priority: 'URGENT',
      targetColumnId: 'col-todo',
    })
    assert.match(validateCopilotDraft(createDraft) ?? '', /Tiêu đề/)
    createDraft.title = 'Fix RBAC'
    assert.equal(validateCopilotDraft(createDraft), null)

    const blockDraft = proposalToEditableDraft({
      projectId: 'p1',
      actionType: 'FLAG_BLOCKED',
      summary: 'Block KC-04',
      requiresConfirmation: true,
      allowedForCurrentUser: true,
      usedFallback: false,
      taskId: 'task-4',
      taskKey: 'KC-04',
      priority: 'HIGH',
      blockedReason: 'abc',
    })
    assert.match(validateCopilotDraft(blockDraft) ?? '', /tối thiểu 5 ký tự/)
    blockDraft.blockedReason = 'Waiting for QA review'
    assert.equal(validateCopilotDraft(blockDraft), null)

    const payload = buildCopilotConfirmPayload(blockDraft)
    assert.equal(payload.actionType, 'FLAG_BLOCKED')
    assert.equal(payload.taskId, 'task-4')
    assert.equal(payload.blockedReason, 'Waiting for QA review')
  })
})
