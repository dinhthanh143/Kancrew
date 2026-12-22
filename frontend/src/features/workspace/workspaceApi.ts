import type { InternalAxiosRequestConfig } from 'axios'
import { api } from '../../lib/api'
import type { ApiResponse } from '../../types/api'
import type {
  InvitationStatus,
  Project,
  ProjectMember,
  ProjectRole,
  UserContact,
} from '../../types/kancrew'

export interface CreateProjectPayload {
  name: string
  keyPrefix?: string
  description?: string
  createDefaultColumns?: boolean
}

export interface ProjectInvitationSummaryDto {
  id: string
  projectId: string
  projectName: string
  invitedByUsername: string
  targetEmail: string
  targetUsername?: string | null
  role: ProjectRole
  status: InvitationStatus
  expiresAt: string
  createdAt?: string
}

export interface InvitationPreviewDto {
  id: string
  projectId: string
  projectName: string
  invitedByUsername: string
  targetEmail: string
  targetUsername?: string | null
  role: ProjectRole
  status: InvitationStatus
  expiresAt: string
}

export interface InvitationDispatchDto {
  processedCount: number
  message: string
}

export interface CreateContactPayload {
  aliasName: string
  email: string
  username?: string | null
  defaultRole?: ProjectRole
  groupName?: string | null
}

export interface RecentCollaboratorDto {
  userId: string
  username: string
  fullName: string
  email: string
  avatarUrl?: string | null
  sharedProjectCount: number
}

export async function fetchMyProjects(status?: 'ACTIVE' | 'ARCHIVED'): Promise<Project[]> {
  const res = await api.get<ApiResponse<Project[]>>('/projects', {
    params: status ? { status } : undefined,
  })
  return res.data?.data ?? []
}

export async function createProjectApi(payload: CreateProjectPayload): Promise<Project> {
  const res = await api.post<ApiResponse<Project>>('/projects', payload)
  if (!res.data?.data) throw new Error('Empty response when creating project')
  return res.data.data
}

export async function fetchProjectMembers(projectId: string): Promise<ProjectMember[]> {
  const res = await api.get<ApiResponse<ProjectMember[]>>(`/projects/${projectId}/members`)
  return res.data?.data ?? []
}

export async function updateMemberRoleApi(
  projectId: string,
  targetUserId: string,
  role: ProjectRole,
): Promise<ProjectMember> {
  const res = await api.patch<ApiResponse<ProjectMember>>(
    `/projects/${projectId}/members/${targetUserId}/role`,
    { role },
  )
  if (!res.data?.data) throw new Error('Empty response when updating member role')
  return res.data.data
}

export async function removeProjectMemberApi(
  projectId: string,
  targetUserId: string,
): Promise<void> {
  await api.delete(`/projects/${projectId}/members/${targetUserId}`)
}

export async function leaveProjectApi(projectId: string): Promise<void> {
  await api.post(`/projects/${projectId}/leave`)
}

export async function fetchProjectInvitations(
  projectId: string,
): Promise<ProjectInvitationSummaryDto[]> {
  const res = await api.get<ApiResponse<ProjectInvitationSummaryDto[]>>(
    `/projects/${projectId}/invitations`,
  )
  return res.data?.data ?? []
}

export async function inviteMemberApi(
  projectId: string,
  identifier: string,
  role: ProjectRole,
): Promise<InvitationDispatchDto> {
  const res = await api.post<ApiResponse<InvitationDispatchDto>>(
    `/projects/${projectId}/invitations`,
    { identifier, role },
  )
  if (!res.data?.data) throw new Error('Empty response when sending invitation')
  return res.data.data
}

export async function inviteCrewPresetApi(
  projectId: string,
  groupName: string,
): Promise<InvitationDispatchDto> {
  const res = await api.post<ApiResponse<InvitationDispatchDto>>(
    `/projects/${projectId}/invitations/crew-preset`,
    { groupName },
  )
  if (!res.data?.data) throw new Error('Empty response when inviting crew preset')
  return res.data.data
}

export async function revokeInvitationApi(
  projectId: string,
  invitationId: string,
): Promise<void> {
  await api.delete(`/projects/${projectId}/invitations/${invitationId}`)
}

export async function fetchPendingInvitations(): Promise<ProjectInvitationSummaryDto[]> {
  const res = await api.get<ApiResponse<ProjectInvitationSummaryDto[]>>('/invitations/pending')
  return res.data?.data ?? []
}

export async function previewInvitationByToken(token: string): Promise<InvitationPreviewDto> {
  const config = {
    params: { token },
    _skipAuth: true,
  } as InternalAxiosRequestConfig & { _skipAuth?: boolean }
  const res = await api.get<ApiResponse<InvitationPreviewDto>>('/invitations/preview', config)
  if (!res.data?.data) throw new Error('Invalid invitation preview response')
  return res.data.data
}

export async function acceptInvitationByToken(token: string): Promise<void> {
  await api.post('/invitations/accept', { token })
}

export async function acceptInvitationById(invitationId: string): Promise<void> {
  await api.post(`/invitations/${invitationId}/accept`)
}

export async function fetchContacts(groupName?: string): Promise<UserContact[]> {
  const res = await api.get<ApiResponse<UserContact[]>>('/contacts', {
    params: groupName ? { groupName } : undefined,
  })
  return res.data?.data ?? []
}

export async function createContactApi(payload: CreateContactPayload): Promise<UserContact> {
  const res = await api.post<ApiResponse<UserContact>>('/contacts', payload)
  if (!res.data?.data) throw new Error('Empty response when creating contact')
  return res.data.data
}

export async function deleteContactApi(contactId: string): Promise<void> {
  await api.delete(`/contacts/${contactId}`)
}

export async function fetchRecentCollaborators(): Promise<RecentCollaboratorDto[]> {
  const res = await api.get<ApiResponse<RecentCollaboratorDto[]>>('/contacts/recent-collaborators')
  return res.data?.data ?? []
}
