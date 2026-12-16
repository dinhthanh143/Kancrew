import { evaluatePasswordStrength } from './passwordStrength.ts'

export const USERNAME_REGEX = /^[a-z0-9._-]{3,30}$/
export const EMAIL_REGEX = /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/

export const RESERVED_USERNAME_KEYWORDS = ['admin', 'root', 'system', 'support'] as const
export const RESERVED_USERNAME_EXACT = new Set([
  'administrator',
  'kancrew',
  'moderator',
  'mod',
  'staff',
  'help',
  'security',
  'noreply',
  'postmaster',
])

export interface FieldValidationResult {
  valid: boolean
  normalized: string
  error?: string
}

export interface FormValidationResult {
  valid: boolean
  errors: Record<string, string>
}

export function normalizeUsername(raw: string): string {
  return raw.trim().replace(/^@+/, '').trim().toLowerCase()
}

export function normalizeEmail(raw: string): string {
  return raw.trim().toLowerCase()
}

export function isReservedUsername(normalizedUsername: string): boolean {
  if (!normalizedUsername) return false
  if (RESERVED_USERNAME_EXACT.has(normalizedUsername)) return true
  return RESERVED_USERNAME_KEYWORDS.some((kw) => normalizedUsername.includes(kw))
}

export function validateUsername(raw: string): FieldValidationResult {
  const trimmed = raw.trim().replace(/^@+/, '').trim()
  const normalized = trimmed.toLowerCase()
  if (!trimmed) {
    return { valid: false, normalized, error: 'Vui lòng nhập @username.' }
  }
  if (!USERNAME_REGEX.test(trimmed)) {
    return {
      valid: false,
      normalized,
      error: 'Chỉ dùng chữ thường a-z, số 0-9, dấu chấm, gạch dưới hoặc gạch ngang (3–30 ký tự).',
    }
  }
  if (isReservedUsername(trimmed)) {
    return {
      valid: false,
      normalized,
      error: 'Username không được chứa từ khóa hệ thống (admin, root, system, support...).',
    }
  }
  return { valid: true, normalized }
}

export function validateFullName(raw: string): FieldValidationResult {
  const normalized = raw.trim()
  if (normalized.length < 2 || normalized.length > 120) {
    return { valid: false, normalized, error: 'Họ và tên phải từ 2 đến 120 ký tự.' }
  }
  return { valid: true, normalized }
}

export function validateEmail(raw: string): FieldValidationResult {
  const normalized = normalizeEmail(raw)
  if (!normalized) {
    return { valid: false, normalized, error: 'Vui lòng nhập địa chỉ email.' }
  }
  if (normalized.length > 255 || !EMAIL_REGEX.test(normalized)) {
    return { valid: false, normalized, error: 'Định dạng email không hợp lệ.' }
  }
  return { valid: true, normalized }
}

export function validatePassword(password: string): { valid: boolean; error?: string } {
  if (!password) {
    return { valid: false, error: 'Vui lòng nhập mật khẩu.' }
  }
  if (password.length > 100) {
    return { valid: false, error: 'Mật khẩu tối đa 100 ký tự.' }
  }
  const strength = evaluatePasswordStrength(password)
  if (!strength.isValidPolicy) {
    return {
      valid: false,
      error: 'Mật khẩu tối thiểu 8 ký tự, phải có chữ hoa, chữ thường và số.',
    }
  }
  return { valid: true }
}

export function validateConfirmPassword(
  password: string,
  confirmPassword: string,
): { valid: boolean; error?: string } {
  if (!confirmPassword) {
    return { valid: false, error: 'Vui lòng xác nhận mật khẩu.' }
  }
  if (confirmPassword !== password) {
    return { valid: false, error: 'Mật khẩu xác nhận chưa khớp.' }
  }
  return { valid: true }
}

export function validateRegisterForm(input: {
  username: string
  fullName: string
  email: string
  password: string
  confirmPassword: string
}): FormValidationResult {
  const errors: Record<string, string> = {}

  const u = validateUsername(input.username)
  if (!u.valid && u.error) errors.username = u.error

  const fn = validateFullName(input.fullName)
  if (!fn.valid && fn.error) errors.fullName = fn.error

  const em = validateEmail(input.email)
  if (!em.valid && em.error) errors.email = em.error

  const pw = validatePassword(input.password)
  if (!pw.valid && pw.error) errors.password = pw.error

  const cpw = validateConfirmPassword(input.password, input.confirmPassword)
  if (!cpw.valid && cpw.error) errors.confirmPassword = cpw.error

  return { valid: Object.keys(errors).length === 0, errors }
}

export function validateLoginForm(input: {
  identifier: string
  password: string
}): FormValidationResult {
  const errors: Record<string, string> = {}
  const id = input.identifier.trim()
  if (!id) {
    errors.identifier = 'Vui lòng nhập email hoặc @username.'
  } else if (id.includes('@') && !id.startsWith('@')) {
    const emailCheck = validateEmail(id)
    if (!emailCheck.valid && emailCheck.error) errors.identifier = emailCheck.error
  } else {
    const clean = normalizeUsername(id)
    if (!USERNAME_REGEX.test(clean)) {
      errors.identifier = 'Username không hợp lệ (3–30 ký tự a-z, 0-9, ., _, -).'
    }
  }

  if (!input.password) {
    errors.password = 'Vui lòng nhập mật khẩu.'
  }

  return { valid: Object.keys(errors).length === 0, errors }
}
