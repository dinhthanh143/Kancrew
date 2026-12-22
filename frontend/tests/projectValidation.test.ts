import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import {
  normalizeKeyPrefix,
  validateContactForm,
  validateInviteIdentifier,
  validateProjectForm,
} from '../src/features/workspace/projectValidation.ts'

describe('synchronized FE/BE project & contacts validation (M2.5)', () => {
  it('validates project name and key prefix matching PostgreSQL constraint', () => {
    assert.equal(normalizeKeyPrefix(' kc '), 'KC')
    assert.equal(validateProjectForm({ name: 'Kancrew', keyPrefix: 'kc' }).valid, true)
    assert.equal(validateProjectForm({ name: '   ', keyPrefix: 'KC' }).valid, false)
    assert.equal(validateProjectForm({ name: 'Kancrew', keyPrefix: 'a' }).valid, false)
    assert.equal(validateProjectForm({ name: 'Kancrew', keyPrefix: 'KC-1' }).valid, false)
  })

  it('validates invite identifier as either @username or email', () => {
    assert.deepEqual(validateInviteIdentifier('  ANH.NM@Kancrew.VN '), {
      valid: true,
      normalized: 'anh.nm@kancrew.vn',
    })
    assert.deepEqual(validateInviteIdentifier(' @MinhAnh '), {
      valid: true,
      normalized: '@minhanh',
    })
    assert.equal(validateInviteIdentifier('bad-email@').valid, false)
    assert.equal(validateInviteIdentifier('@ab').valid, false)
    assert.equal(validateInviteIdentifier('').valid, false)
  })

  it('validates contact form fields and optional username/groupName', () => {
    assert.equal(
      validateContactForm({
        aliasName: 'Minh Anh',
        email: 'anh.nm@kancrew.vn',
        username: '@minhanh',
        groupName: 'Core Dev Crew',
      }).valid,
      true,
    )
    const invalid = validateContactForm({
      aliasName: '',
      email: 'not-email',
      username: 'x!',
      groupName: 'a'.repeat(85),
    })
    assert.equal(invalid.valid, false)
    assert.ok(invalid.errors.aliasName)
    assert.ok(invalid.errors.email)
    assert.ok(invalid.errors.username)
    assert.ok(invalid.errors.groupName)
  })
})
