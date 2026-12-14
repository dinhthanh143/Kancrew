export interface PasswordRules {
  minLength: boolean
  hasLower: boolean
  hasUpper: boolean
  hasDigit: boolean
  hasSpecial: boolean
  longLength: boolean
}

export type PasswordStrengthLevel = 'empty' | 'weak' | 'fair' | 'medium' | 'strong'

export interface PasswordStrengthResult {
  score: 0 | 1 | 2 | 3 | 4
  level: PasswordStrengthLevel
  label: string
  isValidPolicy: boolean
  rules: PasswordRules
}

export function evaluatePasswordStrength(password: string): PasswordStrengthResult {
  const rules: PasswordRules = {
    minLength: password.length >= 8,
    hasLower: /[a-z]/.test(password),
    hasUpper: /[A-Z]/.test(password),
    hasDigit: /\d/.test(password),
    hasSpecial: /[^A-Za-z0-9]/.test(password),
    longLength: password.length >= 12,
  }

  if (password.length === 0) {
    return { score: 0, level: 'empty', label: 'Chưa nhập mật khẩu', isValidPolicy: false, rules }
  }

  const isValidPolicy = rules.minLength && rules.hasLower && rules.hasUpper && rules.hasDigit

  let score: 0 | 1 | 2 | 3 | 4 = 1
  const varietyCount = [rules.hasLower, rules.hasUpper, rules.hasDigit, rules.hasSpecial].filter(
    Boolean,
  ).length

  if (rules.minLength && varietyCount >= 2) score = 2
  if (isValidPolicy) score = 3
  if (isValidPolicy && (rules.hasSpecial || rules.longLength)) score = 4

  const levelMap: Record<1 | 2 | 3 | 4, { level: PasswordStrengthLevel; label: string }> = {
    1: { level: 'weak', label: 'Yếu — Cần thêm chữ hoa, thường và số' },
    2: { level: 'fair', label: 'Trung bình — Gần đạt chuẩn bảo mật' },
    3: { level: 'medium', label: 'Tốt — Đạt chuẩn Kancrew' },
    4: { level: 'strong', label: 'Rất mạnh' },
  }

  return {
    score,
    level: levelMap[score].level,
    label: levelMap[score].label,
    isValidPolicy,
    rules,
  }
}

export function parseSessionDeviceLabel(userAgent?: string | null): string {
  if (!userAgent || !userAgent.trim()) {
    return 'Thiết bị không xác định'
  }
  const ua = userAgent.toLowerCase()

  let browser = 'Trình duyệt'
  if (ua.includes('edg/')) browser = 'Edge'
  else if (ua.includes('chrome/') && !ua.includes('edg/')) browser = 'Chrome'
  else if (ua.includes('firefox/')) browser = 'Firefox'
  else if (ua.includes('safari/') && !ua.includes('chrome/')) browser = 'Safari'

  let os = 'Thiết bị khác'
  if (ua.includes('iphone') || ua.includes('ipad')) os = 'iPhone/iOS'
  else if (ua.includes('android')) os = 'Android'
  else if (ua.includes('windows')) os = 'Windows'
  else if (ua.includes('mac os') || ua.includes('macintosh')) os = 'macOS'
  else if (ua.includes('linux')) os = 'Linux'

  return `${browser} trên ${os}`
}
