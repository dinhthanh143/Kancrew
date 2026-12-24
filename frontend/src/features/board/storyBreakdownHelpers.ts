import type { AiBreakdownDraftTask } from '../../types/kancrew'
import type { StoryBreakdownConfirmItemDto } from './boardApi'

export const MAX_STORY_TITLE_LEN = 200
export const MAX_TASK_TITLE_LEN = 255
export const MAX_BREAKDOWN_BATCH = 30

export function validateBreakdownGenerateInput(
  storyId: string,
  customTitle: string,
  customContext: string,
): string | null {
  if (storyId.trim()) {
    return null
  }
  if (!customTitle.trim() && !customContext.trim()) {
    return 'Vui lòng chọn User Story hoặc nhập mô tả / ngữ cảnh công việc.'
  }
  if (customTitle.trim().length > MAX_STORY_TITLE_LEN) {
    return `Tiêu đề tối đa ${MAX_STORY_TITLE_LEN} ký tự.`
  }
  if (customContext.trim().length > 2000) {
    return 'Ngữ cảnh bổ sung tối đa 2000 ký tự.'
  }
  return null
}

export function validateStoryCreationInput(title: string): string | null {
  const trimmed = title.trim()
  if (!trimmed) {
    return 'Tiêu đề User Story là bắt buộc.'
  }
  if (trimmed.length > MAX_STORY_TITLE_LEN) {
    return `Tiêu đề User Story tối đa ${MAX_STORY_TITLE_LEN} ký tự.`
  }
  return null
}

export function validateBreakdownDraft(
  draft: AiBreakdownDraftTask,
  validColumnIds: Set<string>,
): string | null {
  const title = draft.title.trim()
  if (!title) {
    return 'Thiếu tiêu đề task.'
  }
  if (title.length > MAX_TASK_TITLE_LEN) {
    return `Tiêu đề vượt quá ${MAX_TASK_TITLE_LEN} ký tự.`
  }
  if (!draft.columnId || !validColumnIds.has(draft.columnId)) {
    return 'Vui lòng chọn cột đích hợp lệ thuộc dự án.'
  }
  if (Number.isNaN(draft.estimateHours) || draft.estimateHours < 0 || draft.estimateHours > 999.99) {
    return 'Estimate giờ phải từ 0 đến 999.99.'
  }
  return null
}

export function createManualBreakdownDraft(defaultColumnId: string, index: number): AiBreakdownDraftTask {
  return {
    tempId: `manual-${Date.now()}-${index}`,
    selected: true,
    title: '',
    description: '',
    priority: 'MEDIUM',
    estimateHours: 2,
    assigneeId: null,
    columnId: defaultColumnId,
  }
}

export function buildBreakdownConfirmPayload(
  storyId: string,
  drafts: AiBreakdownDraftTask[],
): { storyId: string | null; tasks: StoryBreakdownConfirmItemDto[] } {
  const tasks = drafts
    .filter((d) => d.selected)
    .slice(0, MAX_BREAKDOWN_BATCH)
    .map((d) => ({
      title: d.title.trim(),
      description: d.description.trim() ? d.description.trim() : null,
      priority: d.priority,
      estimateHours: d.estimateHours,
      columnId: d.columnId,
      assigneeId: d.assigneeId || null,
    }))

  return {
    storyId: storyId.trim() ? storyId.trim() : null,
    tasks,
  }
}
