import type { WebhookEvent, WebhookProvider } from '../../types/kancrew'

export const WEBHOOK_EVENTS: { value: WebhookEvent; label: string }[] = [
  { value: 'TASK_BLOCKED', label: 'Task bị Blocked' },
  { value: 'TASK_OVERDUE', label: 'Task quá hạn' },
  { value: 'WEEKLY_REPORT_READY', label: 'Báo cáo tuần mới' },
]

export const WEBHOOK_PROVIDERS: { value: WebhookProvider; label: string }[] = [
  { value: 'ZALO_BOT', label: 'Zalo Bot' },
  { value: 'ZALO_OA', label: 'Zalo OA' },
  { value: 'N8N', label: 'n8n Workflow' },
  { value: 'GENERIC', label: 'Generic JSON' },
]

function isPrivateOrLoopbackIpV4(host: string): boolean {
  const parts = host.split('.')
  if (parts.length !== 4 || parts.some((p) => !/^\d{1,3}$/.test(p))) {
    return false
  }
  const nums = parts.map(Number)
  if (nums.some((n) => n < 0 || n > 255)) {
    return false
  }
  const [a, b] = nums
  if (a === 0 || a === 10 || a === 127) return true
  if (a === 100 && b >= 64 && b <= 127) return true
  if (a === 169 && b === 254) return true
  if (a === 172 && b >= 16 && b <= 31) return true
  if (a === 192 && b === 168) return true
  if (a === 198 && (b === 18 || b === 19)) return true
  return false
}

export function validateWebhookUrl(rawUrl: string): { valid: boolean; error?: string } {
  const trimmed = rawUrl.trim()
  if (!trimmed) {
    return { valid: false, error: 'Vui lòng nhập Webhook URL.' }
  }
  if (trimmed.length > 500) {
    return { valid: false, error: 'Webhook URL tối đa 500 ký tự.' }
  }

  let parsed: URL
  try {
    parsed = new URL(trimmed)
  } catch {
    return { valid: false, error: 'Webhook URL không đúng định dạng.' }
  }

  if (parsed.protocol !== 'https:' && parsed.protocol !== 'http:') {
    return { valid: false, error: 'Webhook URL phải dùng giao thức https:// hoặc http://.' }
  }
  if (parsed.username || parsed.password) {
    return { valid: false, error: 'Không được nhúng username/password vào Webhook URL.' }
  }

  const host = parsed.hostname.replace(/^\[|\]$/g, '').toLowerCase()
  if (!host) {
    return { valid: false, error: 'Hostname của Webhook URL không hợp lệ.' }
  }
  if (
    host === 'localhost' ||
    host.endsWith('.localhost') ||
    host.endsWith('.local') ||
    host.endsWith('.internal') ||
    host === '0.0.0.0' ||
    host === '::1' ||
    host === '::' ||
    host.startsWith('fe80:') ||
    host.startsWith('fc') ||
    host.startsWith('fd') ||
    isPrivateOrLoopbackIpV4(host)
  ) {
    return {
      valid: false,
      error: 'URL bị chặn bởi SSRF Guard (không chấp nhận localhost, Private IP hoặc Link-Local).',
    }
  }

  return { valid: true }
}

export interface WebhookFormErrors {
  name?: string
  webhookUrl?: string
  events?: string
  signingSecret?: string
}

export function validateCreateWebhookForm(input: {
  name: string
  webhookUrl: string
  events: WebhookEvent[]
  signingSecret?: string
}): { valid: boolean; errors: WebhookFormErrors } {
  const errors: WebhookFormErrors = {}
  const name = input.name.trim()
  if (!name) {
    errors.name = 'Vui lòng nhập tên kênh Webhook.'
  } else if (name.length > 100) {
    errors.name = 'Tên kênh tối đa 100 ký tự.'
  }

  const urlCheck = validateWebhookUrl(input.webhookUrl)
  if (!urlCheck.valid) {
    errors.webhookUrl = urlCheck.error
  }

  if (!input.events || input.events.length === 0) {
    errors.events = 'Chọn ít nhất 1 sự kiện kích hoạt.'
  }

  if (input.signingSecret && input.signingSecret.trim().length > 128) {
    errors.signingSecret = 'Signing secret tối đa 128 ký tự.'
  }

  return {
    valid: Object.keys(errors).length === 0,
    errors,
  }
}
