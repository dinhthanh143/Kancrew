import { useNavigate, useParams } from 'react-router-dom'
import { CheckCircle2, FolderKanban, KanbanSquare, Mail } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { acceptInvitation } from '../../store/kancrewSlice'
import { RoleBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'

export function InviteAcceptPage() {
  const { token } = useParams<{ token: string }>()
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const invitations = useSelector((s: RootState) => s.kancrew.invitations)
  const invite = invitations.find((i) => i.token === token) ?? invitations[0]

  const handleAccept = () => {
    if (invite) {
      dispatch(acceptInvitation(invite.token))
      navigate(`/projects/${invite.projectId}/board`)
    } else {
      navigate('/workspace')
    }
  }

  return (
    <div className="min-h-screen bg-wood-board flex items-center justify-center p-4">
      <div className="w-full max-w-lg wood-panel rounded-2xl overflow-hidden">
        <div className="wood-topbar px-6 py-5 flex items-center gap-3">
          <div className="w-10 h-10 rounded-xl bg-[#D97706] flex items-center justify-center shadow">
            <KanbanSquare className="w-6 h-6 text-white" aria-hidden="true" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-[#FDF8F0]">Lời mời tham gia Project</h1>
            <p className="text-xs text-[#DFD0B8]">Xác nhận tham gia bảng Kanban nhóm trên Kancrew</p>
          </div>
        </div>

        <div className="p-6 space-y-5">
          {invite ? (
            <>
              <div className="p-4 rounded-xl bg-[#EFE6D5] border border-[#CBB697] space-y-3">
                <div className="flex items-center justify-between gap-2">
                  <div className="flex items-center gap-2">
                    <FolderKanban className="w-5 h-5 text-[#5D4037]" aria-hidden="true" />
                    <span className="font-bold text-base text-[#2C1E16]">{invite.projectName}</span>
                  </div>
                  <RoleBadge role={invite.role} />
                </div>
                <p className="text-xs text-[#6B5848]">
                  Người mời: <span className="font-mono-code font-semibold text-[#2C1E16]">@{invite.invitedByUsername}</span>
                </p>
                <p className="text-xs text-[#6B5848] flex items-center gap-1.5">
                  <Mail className="w-3.5 h-3.5" aria-hidden="true" />
                  Email được mời: <span className="font-medium text-[#2C1E16]">{invite.targetEmail}</span>
                </p>
              </div>

              {invite.status === 'ACCEPTED' ? (
                <div className="flex items-center gap-2 text-sm text-[#3F6212] font-semibold">
                  <CheckCircle2 className="w-5 h-5" aria-hidden="true" />
                  Bạn đã chấp nhận lời mời này.
                </div>
              ) : null}

              <div className="flex flex-col sm:flex-row gap-3">
                <WoodyButton variant="primary" size="lg" className="flex-1" onClick={handleAccept}>
                  Chấp nhận &amp; Vào Board
                </WoodyButton>
                <WoodyButton variant="secondary" size="lg" onClick={() => navigate('/workspace')}>
                  Về Workspace
                </WoodyButton>
              </div>
            </>
          ) : (
            <p className="text-sm text-[#6B5848]">Không tìm thấy lời mời hợp lệ.</p>
          )}
        </div>
      </div>
    </div>
  )
}
