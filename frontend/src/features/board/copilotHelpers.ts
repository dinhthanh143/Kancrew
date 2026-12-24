import type { Priority } from '../../types/kancrew'
import type { CopilotActionType, CopilotConfirmPayloadDto, CopilotProposalDto } from './boardApi'

export const COPILOT_ACTION_LABELS: Record<CopilotActionType, string> = {
  CREATE_TASK: 'Tạo thẻ mới',
  MOVE_TASK: 'Di chuyển cột',
  ASSIGN_TASK: 'Giao thành viên',
  FLAG_BLOCKED: 'Gắn cờ Blocked',
  QUERY_SUMMARY: 'Tóm tắt / Đọc dữ liệu',
}

export interface CopilotEditableDraft {
  actionType: CopilotActionType
  taskId: string
  taskKey: string
  title: string
  description: string
  priority: Priority
  targetColumnId: string
  assigneeId: string
  blockedReason: string
}

export function proposalToEditableDraft(proposal: CopilotProposalDto): CopilotEditableDraft {
  return {
    actionType: proposal.actionType,
    taskId: proposal.taskId ?? '',
    taskKey: proposal.taskKey ?? '',
    title: proposal.title ?? '',
    description: proposal.description ?? '',
    priority: proposal.priority ?? 'MEDIUM',
    targetColumnId: proposal.targetColumnId ?? '',
    assigneeId: proposal.assigneeId ?? '',
    blockedReason: proposal.blockedReason ?? '',
  }
}

export function validateCopilotDraft(draft: CopilotEditableDraft): string | null {
  switch (draft.actionType) {
    case 'QUERY_SUMMARY':
      return 'Thao tác chỉ đọc không cần xác nhận.'
    case 'CREATE_TASK':
      if (!draft.title.trim()) return 'Tiêu đề task là bắt buộc.'
      if (draft.title.trim().length > 255) return 'Tiêu đề không quá 255 ký tự.'
      if (!draft.targetColumnId) return 'Vui lòng chọn cột đích.'
      return null
    case 'MOVE_TASK':
      if (!draft.taskId) return 'Không tìm thấy task đích trong dự án.'
      if (!draft.targetColumnId) return 'Vui lòng chọn cột đích.'
      return null
    case 'ASSIGN_TASK':
      if (!draft.taskId) return 'Không tìm thấy task đích trong dự án.'
      return null
    case 'FLAG_BLOCKED':
      if (!draft.taskId) return 'Không tìm thấy task đích trong dự án.'
      if (draft.blockedReason.trim().length < 5) {
        return 'Lý do Blocked bắt buộc tối thiểu 5 ký tự.'
      }
      return null
  }
}

export function buildCopilotConfirmPayload(draft: CopilotEditableDraft): CopilotConfirmPayloadDto {
  return {
    actionType: draft.actionType,
    taskId: draft.taskId || null,
    title: draft.title.trim() || null,
    description: draft.description.trim() || null,
    priority: draft.priority,
    targetColumnId: draft.targetColumnId || null,
    assigneeId: draft.assigneeId || null,
    blockedReason: draft.blockedReason.trim() || null,
  }
}
