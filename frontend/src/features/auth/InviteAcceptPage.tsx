import { useEffect, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { AlertCircle, CheckCircle2, FolderKanban, KanbanSquare, Mail } from 'lucide-react'
import { useDispatch, useSelector } from 'react-redux'
import type { RootState } from '../../store'
import { acceptInvitation } from '../../store/kancrewSlice'
import { RoleBadge, WoodyButton } from '../../components/ui/WoodyPrimitives'
import { useToast } from '../../components/ui/toastContext'
import { extractApiError } from '../../lib/apiError'
import {
  acceptInvitationByToken,
  previewInvitationByToken,
  type InvitationPreviewDto,
} from '../workspace/workspaceApi'

export function InviteAcceptPage() {
  const { token } = useParams<{ token: string }>()
  const navigate = useNavigate()
  const dispatch = useDispatch()
  const toast = useToast()
  const user = useSelector((s: RootState) => s.auth.user)
  const accessToken = useSelector((s: RootState) => s.auth.accessToken)
  const mockInvitations = useSelector((s: RootState) => s.kancrew.invitations)

  const useLiveApi = Boolean(accessToken && accessToken !== 'draft-demo-jwt')
  const [liveInvite, setLiveInvite] = useState<InvitationPreviewDto | null>(null)
  const [loading, setLoading] = useState(Boolean(token && useLiveApi))
  const [liveError, setLiveError] = useState<string | null>(null)
  const [accepting, setAccepting] = useState(false)

  const invite = useLiveApi
    ? liveInvite
    : (mockInvitations.find((i) => i.token === token) ?? mockInvitations[0] ?? null)
  const errorMsg = !token ? 'Thiếu mã lời mời hợp lệ.' : liveError

  useEffect(() => {
    if (!token || !useLiveApi) return
    let active = true

    previewInvitationByToken(token)
      .then((data) => {
        if (!active) return
        setLiveInvite(data)
      })
      .catch((err) => {
        if (!active) return
        setLiveError(extractApiError(err).message)
      })
      .finally(() => {
        if (active) setLoading(false)
      })
    return () => {
      active = false
    }
  }, [token, useLiveApi])

  const handleAccept = async () => {
    if (!invite || !token) {
      navigate('/workspace')
      return
    }
    if (!useLiveApi) {
      dispatch(acceptInvitation(token))
      navigate(`/projects/${invite.projectId}/board`)
      return
    }
    setAccepting(true)
    try {
      await acceptInvitationByToken(token)
      toast.success('Đã tham gia project', `Chào mừng bạn đến với ${invite.projectName}.`)
      navigate(`/projects/${invite.projectId}/board`)
    } catch (err) {
      const parsed = extractApiError(err)
      setLiveError(parsed.message)
      toast.error('Không thể chấp nhận lời mời', parsed.message)
    } finally {
      setAccepting(false)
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
          {loading ? (
            <p className="text-sm text-[#6B5848]">Đang kiểm tra mã lời mời...</p>
          ) : errorMsg ? (
            <div role="alert" className="p-4 rounded-xl bg-[#FEF2F2] border border-[#FECACA] flex items-start gap-2.5 text-sm text-[#B91C1C]">
              <AlertCircle className="w-5 h-5 shrink-0 mt-0.5" aria-hidden="true" />
              <div>
                <p className="font-semibold">Lời mời không hợp lệ hoặc đã hết hạn</p>
                <p className="text-xs mt-1">{errorMsg}</p>
              </div>
            </div>
          ) : invite ? (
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
                  Người mời:{' '}
                  <span className="font-mono-code font-semibold text-[#2C1E16]">@{invite.invitedByUsername}</span>
                </p>
                <p className="text-xs text-[#6B5848] flex items-center gap-1.5">
                  <Mail className="w-3.5 h-3.5" aria-hidden="true" />
                  Email được mời: <span className="font-medium text-[#2C1E16]">{invite.targetEmail}</span>
                </p>
              </div>

              {invite.status === 'ACCEPTED' && (
                <div className="flex items-center gap-2 text-sm text-[#3F6212] font-semibold">
                  <CheckCircle2 className="w-5 h-5" aria-hidden="true" />
                  Bạn đã chấp nhận lời mời này.
                </div>
              )}

              {user ? (
                <div className="flex flex-col sm:flex-row gap-3">
                  <WoodyButton
                    variant="primary"
                    size="lg"
                    className="flex-1"
                    disabled={accepting}
                    onClick={() => void handleAccept()}
                  >
                    {accepting ? 'Đang xử lý...' : 'Chấp nhận & Vào Board'}
                  </WoodyButton>
                  <WoodyButton variant="secondary" size="lg" onClick={() => navigate('/workspace')}>
                    Về Workspace
                  </WoodyButton>
                </div>
              ) : (
                <div className="flex flex-col sm:flex-row gap-3">
                  <Link
                    to={`/register?inviteToken=${encodeURIComponent(token ?? '')}`}
                    className="flex-1 inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[#D97706] hover:bg-[#B45309] text-white text-sm font-semibold"
                  >
                    Đăng ký &amp; Tham gia
                  </Link>
                  <Link
                    to="/login"
                    className="inline-flex items-center justify-center px-4 py-2.5 rounded-lg bg-[#EFE6D5] border border-[#CBB697] text-[#2C1E16] text-sm font-semibold"
                  >
                    Đăng nhập
                  </Link>
                </div>
              )}
            </>
          ) : (
            <p className="text-sm text-[#6B5848]">Không tìm thấy lời mời hợp lệ.</p>
          )}
        </div>
      </div>
    </div>
  )
}
