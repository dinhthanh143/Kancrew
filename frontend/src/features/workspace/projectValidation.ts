import {
  EMAIL_REGEX,
  USERNAME_REGEX,
  normalizeEmail,
  normalizeUsername,
} from '../auth/authValidation.ts'

export const PROJECT_KEY_PREFIX_REGEX = /^[A-Z0-9]{2,10}$/

export interface ValidationOutcome {
  valid: boolean
  errors: Record<string, string>
}

export interface ProjectFormInput {
  name: string
  keyPrefix: string
  description?: string
}

export interface ContactFormInput {
  aliasName: string
  email: string
  username?: string
  groupName?: string
}

export function normalizeKeyPrefix(raw: string): string {
  return raw.trim().toUpperCase()
}

export function validateProjectForm(input: ProjectFormInput): ValidationOutcome {
  const errors: Record<string, string> = {}
  const trimmedName = input.name.trim()
  if (!trimmedName) {
    errors.name = 'Vui lòng nhập tên project.'
  } else if (trimmedName.length > 150) {
    errors.name = 'Tên project tối đa 150 ký tự.'
  }

  const normalizedPrefix = normalizeKeyPrefix(input.keyPrefix || 'KC')
  if (!PROJECT_KEY_PREFIX_REGEX.test(normalizedPrefix)) {
    errors.keyPrefix = 'Mã prefix gồm 2–10 ký tự chữ hoa hoặc số (A-Z, 0-9).'
  }

  if (input.description && input.description.length > 2000) {
    errors.description = 'Mô tả tối đa 2000 ký tự.'
  }

  return { valid: Object.keys(errors).length === 0, errors }
}

export function validateInviteIdentifier(raw: string): {
  valid: boolean
  normalized: string
  error?: string
} {
  const trimmed = raw.trim()
  if (!trimmed) {
    return { valid: false, normalized: '', error: 'Vui lòng nhập @username hoặc email.' }
  }
  if (trimmed.length > 255) {
    return { valid: false, normalized: trimmed, error: 'Định danh quá dài (tối đa 255 ký tự).' }
  }

  const isEmail = trimmed.includes('@') && !trimmed.startsWith('@')
  if (isEmail) {
    const email = normalizeEmail(trimmed)
    if (!EMAIL_REGEX.test(email)) {
      return { valid: false, normalized: email, error: 'Địa chỉ email không đúng định dạng.' }
    }
    return { valid: true, normalized: email }
  }

  const username = normalizeUsername(trimmed)
  if (!USERNAME_REGEX.test(username)) {
    return {
      valid: false,
      normalized: username,
      error: '@username gồm 3–30 ký tự chữ thường, số, dấu chấm, gạch dưới hoặc gạch ngang.',
    }
  }
  return { valid: true, normalized: `@${username}` }
}

export function validateContactForm(input: ContactFormInput): ValidationOutcome {
  const errors: Record<string, string> = {}
  const alias = input.aliasName.trim()
  if (!alias) {
    errors.aliasName = 'Vui lòng nhập tên gợi nhớ.'
  } else if (alias.length > 120) {
    errors.aliasName = 'Tên gợi nhớ tối đa 120 ký tự.'
  }

  const email = normalizeEmail(input.email)
  if (!email) {
    errors.email = 'Vui lòng nhập địa chỉ email.'
  } else if (email.length > 255 || !EMAIL_REGEX.test(email)) {
    errors.email = 'Địa chỉ email không đúng định dạng.'
  }

  const rawUsername = input.username?.trim() ?? ''
  if (rawUsername) {
    const normalizedUsername = normalizeUsername(rawUsername)
    if (!USERNAME_REGEX.test(normalizedUsername)) {
      errors.username = '@username gồm 3–30 ký tự (a-z, 0-9, ., _, -).'
    }
  }

  if (input.groupName && input.groupName.trim().length > 80) {
    errors.groupName = 'Tên nhóm Crew Preset tối đa 80 ký tự.'
  }

  return { valid: Object.keys(errors).length === 0, errors }
}

export function validateCrewGroupName(raw: string): string | null {
  const trimmed = raw.trim()
  if (!trimmed) return 'Vui lòng nhập tên nhóm Crew Preset.'
  if (trimmed.length > 80) return 'Tên nhóm tối đa 80 ký tự.'
  return null
}
