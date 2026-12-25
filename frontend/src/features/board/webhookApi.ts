import { api } from '../../lib/api'
import type { ApiResponse } from '../../types/api'
import type { Project, ProjectWebhook, WebhookEvent, WebhookProvider } from '../../types/kancrew'

export type WebhookDeliveryStatusDto = 'SUCCESS' | 'FAILED' | 'RETRYING' | 'BLOCKED_SSRF'

export interface ProjectWebhookDto extends ProjectWebhook {
  hasCustomSecret?: boolean
  createdAt?: string
  updatedAt?: string
}

export interface WebhookDeliveryLogDto {
  id: string
  webhookId: string
  projectId: string
  eventType: string
  httpStatus: number | null
  responseSnippet: string | null
  attemptCount: number
  latencyMs: number
  status: WebhookDeliveryStatusDto
  isTest: boolean
  errorMessage: string | null
  deliveredAt: string | null
  createdAt: string
}

export async function fetchProjectDetailApi(projectId: string): Promise<Project> {
  const res = await api.get<ApiResponse<Project>>(`/projects/${projectId}`)
  if (!res.data?.data) throw new Error('Empty response loading project')
  return res.data.data
}

export async function updateProjectEmailNotifyApi(
  projectId: string,
  emailNotify: boolean,
): Promise<Project> {
  const res = await api.patch<ApiResponse<Project>>(`/projects/${projectId}`, { emailNotify })
  if (!res.data?.data) throw new Error('Failed to update email notification preference')
  return res.data.data
}

export async function fetchProjectWebhooksApi(projectId: string): Promise<ProjectWebhookDto[]> {
  const res = await api.get<ApiResponse<ProjectWebhookDto[]>>(`/projects/${projectId}/webhooks`)
  return res.data?.data ?? []
}

export async function createProjectWebhookApi(
  projectId: string,
  payload: {
    name: string
    provider: WebhookProvider
    webhookUrl: string
    events: WebhookEvent[]
    signingSecret?: string
    active?: boolean
  },
): Promise<ProjectWebhookDto> {
  const res = await api.post<ApiResponse<ProjectWebhookDto>>(
    `/projects/${projectId}/webhooks`,
    payload,
  )
  if (!res.data?.data) throw new Error('Empty response creating webhook')
  return res.data.data
}

export async function updateProjectWebhookApi(
  projectId: string,
  webhookId: string,
  payload: {
    name?: string
    provider?: WebhookProvider
    webhookUrl?: string
    events?: WebhookEvent[]
    active?: boolean
    signingSecret?: string
    clearSigningSecret?: boolean
  },
): Promise<ProjectWebhookDto> {
  const res = await api.patch<ApiResponse<ProjectWebhookDto>>(
    `/projects/${projectId}/webhooks/${webhookId}`,
    payload,
  )
  if (!res.data?.data) throw new Error('Empty response updating webhook')
  return res.data.data
}

export async function deleteProjectWebhookApi(projectId: string, webhookId: string): Promise<void> {
  await api.delete(`/projects/${projectId}/webhooks/${webhookId}`)
}

export async function fetchWebhookDeliveriesApi(
  projectId: string,
  webhookId?: string,
): Promise<WebhookDeliveryLogDto[]> {
  const res = await api.get<ApiResponse<WebhookDeliveryLogDto[]>>(
    `/projects/${projectId}/webhooks/deliveries`,
    { params: webhookId ? { webhookId } : undefined },
  )
  return res.data?.data ?? []
}

export async function testProjectWebhookApi(
  projectId: string,
  webhookId: string,
): Promise<WebhookDeliveryLogDto> {
  const res = await api.post<ApiResponse<WebhookDeliveryLogDto>>(
    `/projects/${projectId}/webhooks/${webhookId}/test`,
  )
  if (!res.data?.data) throw new Error('Empty response testing webhook')
  return res.data.data
}
