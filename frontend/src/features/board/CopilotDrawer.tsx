import { useState } from 'react'
import { AlertCircle, Bot, Check, Loader2, Lock, Send, Sparkles, X } from 'lucide-react'
import type { KanbanColumn, Priority, TaskCard } from '../../types/kancrew'
import { WoodyButton } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  confirmCopilotActionApi,
  proposeCopilotActionApi,
  type CopilotProposalDto,
} from './boardApi'
import {
  COPILOT_ACTION_LABELS,
  buildCopilotConfirmPayload,
  proposalToEditableDraft,
  validateCopilotDraft,
  type CopilotEditableDraft,
} from './copilotHelpers'

interface CopilotDrawerProps {
  open: boolean
  projectId: string
  useLiveApi: boolean
  canEdit: boolean
  columns: KanbanColumn[]
  tasks: TaskCard[]
  assigneeOptions: Array<{ userId: string; username: string; fullName?: string }>
  onActionConfirmed?: () => void
  onClose: () => void
}

interface ChatEntry {
  id: string
  role: 'user' | 'assistant'
  text: string
  usedFallback?: boolean
}

const QUICK_PROMPTS = [
  'Tóm tắt tiến độ board hiện tại',
  'Tạo card URGENT kiểm tra phân quyền RBAC',
  'Chuyển KC-04 sang cột Review',
  'Đánh dấu KC-06 bị Blocked do chờ review API',
]

export function CopilotDrawer({
  open,
  projectId,
  useLiveApi,
  canEdit,
  columns,
  tasks,
  assigneeOptions,
  onActionConfirmed,
  onClose,
}: CopilotDrawerProps) {
  const toast = useToast()
  const [input, setInput] = useState('')
  const [sending, setSending] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [errorMessage, setErrorMessage] = useState<string | null>(null)
  const [messages, setMessages] = useState<ChatEntry[]>([
    {
      id: 'welcome',
      role: 'assistant',
      text: 'Xin chào! Tôi là Kancrew Board Copilot. Nhập lệnh tự nhiên để tạo, di chuyển, giao việc, gắn cờ Blocked hoặc tóm tắt bảng (mọi thao tác ghi luôn qua bước HITL xác nhận).',
    },
  ])
  const [pendingProposal, setPendingProposal] = useState<CopilotProposalDto | null>(null)
  const [draft, setDraft] = useState<CopilotEditableDraft | null>(null)

  if (!open) return null

  const draftError = draft ? validateCopilotDraft(draft) : null
  const canConfirmWrite = Boolean(
    canEdit &&
      pendingProposal?.requiresConfirmation &&
      pendingProposal.allowedForCurrentUser &&
      draft &&
      !draftError,
  )

  const handlePropose = async (promptText?: string) => {
    const trimmed = (promptText ?? input).trim()
    if (!trimmed) return

    setInput('')
    setErrorMessage(null)
    setPendingProposal(null)
    setDraft(null)
    setMessages((prev) => [
      ...prev,
      { id: `u-${Date.now()}`, role: 'user', text: trimmed },
    ])

    if (!useLiveApi) {
      const lower = trimmed.toLowerCase()
      const firstCol = columns.find((c) => !c.isDoneColumn) ?? columns[0]
      if (lower.includes('tóm tắt') || lower.includes('summary')) {
        setMessages((prev) => [
          ...prev,
          {
            id: `a-${Date.now()}`,
            role: 'assistant',
            text: `Board hiện có ${tasks.length} thẻ trên ${columns.length} cột, trong đó ${tasks.filter((t) => t.isBlocked).length} thẻ đang Blocked.`,
          },
        ])
      } else {
        const mockProposal: CopilotProposalDto = {
          projectId,
          actionType: 'CREATE_TASK',
          summary: `Đề xuất tạo thẻ mới từ lệnh: "${trimmed}"`,
          requiresConfirmation: true,
          allowedForCurrentUser: canEdit,
          usedFallback: false,
          title: trimmed.slice(0, 120),
          priority: lower.includes('urgent') ? 'URGENT' : 'HIGH',
          targetColumnId: firstCol?.id ?? null,
          targetColumnName: firstCol?.name ?? null,
          assigneeId: assigneeOptions[0]?.userId ?? null,
          assigneeUsername: assigneeOptions[0]?.username ?? null,
        }
        setPendingProposal(mockProposal)
        setDraft(proposalToEditableDraft(mockProposal))
        setMessages((prev) => [
          ...prev,
          { id: `a-${Date.now()}`, role: 'assistant', text: mockProposal.summary },
        ])
      }
      return
    }

    setSending(true)
    try {
      const proposal = await proposeCopilotActionApi(projectId, trimmed)
      setMessages((prev) => [
        ...prev,
        {
          id: `a-${Date.now()}`,
          role: 'assistant',
          text: proposal.summary,
          usedFallback: proposal.usedFallback,
        },
      ])
      if (proposal.requiresConfirmation && !proposal.usedFallback) {
        setPendingProposal(proposal)
        setDraft(proposalToEditableDraft(proposal))
      }
    } catch (err) {
      const msg = extractApiError(err).message || 'Không thể kết nối AI Copilot.'
      setErrorMessage(msg)
    } finally {
      setSending(false)
    }
  }

  const handleConfirm = async () => {
    if (!pendingProposal || !draft || !canConfirmWrite) return

    if (!useLiveApi) {
      toast.info('Kết nối backend API để thực thi thao tác Board Copilot thật.')
      setPendingProposal(null)
      setDraft(null)
      return
    }

    setConfirming(true)
    setErrorMessage(null)
    try {
      const result = await confirmCopilotActionApi(projectId, buildCopilotConfirmPayload(draft))
      setMessages((prev) => [
        ...prev,
        { id: `c-${Date.now()}`, role: 'assistant', text: `✓ ${result.message}` },
      ])
      toast.success(result.message)
      setPendingProposal(null)
      setDraft(null)
      onActionConfirmed?.()
    } catch (err) {
      const msg = extractApiError(err).message || 'Không thể thực thi thao tác Copilot.'
      setErrorMessage(msg)
      toast.error(msg)
    } finally {
      setConfirming(false)
    }
  }

  return (
    <aside
      aria-label="Kancrew AI Board Copilot"
      className="fixed inset-y-0 right-0 z-50 w-full max-w-md bg-[#FAF5EB] border-l border-[#CBB697] shadow-2xl flex flex-col"
    >
      {/* Header */}
      <div className="px-4 py-3.5 bg-[#3E2723] text-[#FDF8F0] flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          <Bot className="w-5 h-5 text-[#FBBF24] shrink-0" aria-hidden="true" />
          <div className="min-w-0">
            <h2 className="text-sm font-bold truncate">AI 3 — Board Copilot (HITL)</h2>
            <p className="text-[11px] text-[#E6DAC6] truncate">
              Whitelist an toàn · Không tự ghi DB khi chưa xác nhận
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={onClose}
          aria-label="Đóng Copilot Drawer"
          className="p-1.5 rounded-lg hover:bg-white/10 text-[#FDF8F0] cursor-pointer"
        >
          <X className="w-4 h-4" aria-hidden="true" />
        </button>
      </div>

      {/* Chat Transcript */}
      <div className="flex-1 overflow-y-auto p-4 space-y-3 wood-scroll">
        {messages.map((m) => (
          <div
            key={m.id}
            className={`flex ${m.role === 'user' ? 'justify-end' : 'justify-start'}`}
          >
            <div
              className={`max-w-[88%] px-3 py-2 rounded-xl text-xs leading-relaxed border ${
                m.role === 'user'
                  ? 'bg-[#3E2723] text-[#FDF8F0] border-[#2A1A17]'
                  : m.usedFallback
                    ? 'bg-[#FEF3C7] text-[#92400E] border-[#F59E0B]/50'
                    : 'bg-[#FFFDF8] text-[#2C1E16] border-[#E6DAC6]'
              }`}
            >
              {m.text}
            </div>
          </div>
        ))}

        {sending && (
          <div className="flex items-center gap-2 text-xs text-[#6B5848]">
            <Loader2 className="w-3.5 h-3.5 animate-spin text-[#D97706]" aria-hidden="true" />
            Đang phân tích lệnh...
          </div>
        )}

        {/* HITL Action Preview Card */}
        {pendingProposal && draft && (
          <div className="p-3.5 rounded-xl bg-[#FFFDF8] border-2 border-[#D97706] shadow-sm space-y-3">
            <div className="flex items-center justify-between gap-2">
              <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-md bg-[#FEF3C7] text-[#92400E] text-[11px] font-bold">
                <Sparkles className="w-3 h-3" aria-hidden="true" />
                {COPILOT_ACTION_LABELS[draft.actionType]}
              </span>
              {(!canEdit || !pendingProposal.allowedForCurrentUser) && (
                <span className="inline-flex items-center gap-1 text-[10px] font-semibold text-[#6B5848] bg-[#EFE6D5] px-2 py-0.5 rounded">
                  <Lock className="w-3 h-3" aria-hidden="true" />
                  Chỉ xem (VIEWER)
                </span>
              )}
            </div>

            {draft.actionType !== 'CREATE_TASK' && (
              <div>
                <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                  Task mục tiêu
                </label>
                <select
                  aria-label="Chọn task mục tiêu"
                  value={draft.taskId}
                  onChange={(e) => {
                    const matched = tasks.find((t) => t.id === e.target.value)
                    setDraft({
                      ...draft,
                      taskId: e.target.value,
                      taskKey: matched?.taskKey ?? '',
                    })
                  }}
                  className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                >
                  <option value="">-- Chọn task --</option>
                  {tasks.map((t) => (
                    <option key={t.id} value={t.id}>
                      {t.taskKey} — {t.title}
                    </option>
                  ))}
                </select>
              </div>
            )}

            {draft.actionType === 'CREATE_TASK' && (
              <>
                <div>
                  <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                    Tiêu đề task *
                  </label>
                  <input
                    type="text"
                    maxLength={255}
                    aria-label="Tiêu đề task Copilot"
                    value={draft.title}
                    onChange={(e) => setDraft({ ...draft, title: e.target.value })}
                    className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                  />
                </div>
                <div>
                  <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                    Độ ưu tiên
                  </label>
                  <select
                    aria-label="Độ ưu tiên Copilot"
                    value={draft.priority}
                    onChange={(e) => setDraft({ ...draft, priority: e.target.value as Priority })}
                    className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                  >
                    <option value="LOW">LOW</option>
                    <option value="MEDIUM">MEDIUM</option>
                    <option value="HIGH">HIGH</option>
                    <option value="URGENT">URGENT</option>
                  </select>
                </div>
              </>
            )}

            {(draft.actionType === 'CREATE_TASK' || draft.actionType === 'MOVE_TASK') && (
              <div>
                <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                  Cột đích *
                </label>
                <select
                  aria-label="Cột đích Copilot"
                  value={draft.targetColumnId}
                  onChange={(e) => setDraft({ ...draft, targetColumnId: e.target.value })}
                  className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                >
                  <option value="">-- Chọn cột --</option>
                  {columns.map((c) => (
                    <option key={c.id} value={c.id}>
                      {c.name}
                    </option>
                  ))}
                </select>
              </div>
            )}

            {(draft.actionType === 'CREATE_TASK' || draft.actionType === 'ASSIGN_TASK') && (
              <div>
                <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                  Giao cho (@username)
                </label>
                <select
                  aria-label="Assignee Copilot"
                  value={draft.assigneeId}
                  onChange={(e) => setDraft({ ...draft, assigneeId: e.target.value })}
                  className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                >
                  <option value="">-- Chưa gán --</option>
                  {assigneeOptions.map((m) => (
                    <option key={m.userId} value={m.userId}>
                      @{m.username}
                    </option>
                  ))}
                </select>
              </div>
            )}

            {draft.actionType === 'FLAG_BLOCKED' && (
              <div>
                <label className="block text-[11px] font-semibold text-[#6B5848] mb-0.5">
                  Lý do Blocked (tối thiểu 5 ký tự) *
                </label>
                <input
                  type="text"
                  aria-label="Lý do Blocked Copilot"
                  value={draft.blockedReason}
                  onChange={(e) => setDraft({ ...draft, blockedReason: e.target.value })}
                  className="w-full px-2 py-1.5 rounded-lg bg-white border border-[#CBB697] text-xs"
                />
              </div>
            )}

            {draftError && (
              <p className="text-[11px] font-medium text-[#B91C1C]">{draftError}</p>
            )}

            <div className="flex justify-end gap-2 pt-1">
              <WoodyButton
                type="button"
                size="sm"
                variant="secondary"
                onClick={() => {
                  setPendingProposal(null)
                  setDraft(null)
                }}
                disabled={confirming}
              >
                Hủy
              </WoodyButton>
              {canEdit && pendingProposal.allowedForCurrentUser && (
                <WoodyButton
                  type="button"
                  size="sm"
                  variant="primary"
                  onClick={() => void handleConfirm()}
                  disabled={confirming || !canConfirmWrite}
                >
                  <Check className="w-3.5 h-3.5" aria-hidden="true" />
                  {confirming ? 'Đang thực thi...' : 'Xác nhận'}
                </WoodyButton>
              )}
            </div>
          </div>
        )}

        {errorMessage && (
          <div className="p-3 rounded-lg bg-[#FEF2F2] border border-[#FCA5A5] text-xs text-[#B91C1C] flex items-center gap-2" role="alert">
            <AlertCircle className="w-4 h-4 shrink-0" aria-hidden="true" />
            <span>{errorMessage}</span>
          </div>
        )}
      </div>

      {/* Quick Prompts & Input */}
      <div className="p-3 border-t border-[#CBB697] bg-[#EFE6D5] space-y-2">
        <div className="flex flex-wrap gap-1.5">
          {QUICK_PROMPTS.map((q) => (
            <button
              key={q}
              type="button"
              onClick={() => void handlePropose(q)}
              disabled={sending}
              className="px-2 py-1 rounded-md bg-[#FFFDF8] hover:bg-[#FAF5EB] border border-[#CBB697] text-[10px] text-[#5D4037] font-medium cursor-pointer disabled:opacity-50"
            >
              {q}
            </button>
          ))}
        </div>

        <form
          onSubmit={(e) => {
            e.preventDefault()
            void handlePropose()
          }}
          className="flex items-center gap-2"
        >
          <input
            type="text"
            maxLength={1000}
            aria-label="Nhập lệnh cho AI Board Copilot"
            value={input}
            onChange={(e) => setInput(e.target.value)}
            placeholder="VD: Tạo card URGENT cho @hoangnam..."
            className="flex-1 px-3 py-2 rounded-lg bg-[#FFFDF8] border border-[#CBB697] text-xs focus:outline-none focus:border-[#D97706]"
          />
          <WoodyButton
            type="submit"
            size="sm"
            variant="primary"
            disabled={sending || !input.trim()}
            aria-label="Gửi lệnh tới Copilot"
          >
            <Send className="w-3.5 h-3.5" aria-hidden="true" />
          </WoodyButton>
        </form>
      </div>
    </aside>
  )
}
