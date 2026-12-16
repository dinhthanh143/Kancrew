import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import {
  normalizeEmail,
  normalizeUsername,
  validateEmail,
  validateFullName,
  validatePassword,
  validateRegisterForm,
  validateUsername,
} from '../src/features/auth/authValidation.ts'

describe('synchronized FE/BE authValidation rules', () => {
  it('normalizes username and email consistently with backend', () => {
    assert.equal(normalizeUsername('  @DinhThanh.Dev  '), 'dinhthanh.dev')
    assert.equal(normalizeEmail('  Thanh.DD@Kancrew.VN '), 'thanh.dd@kancrew.vn')
  })

  it('validates username format and blocks reserved keywords', () => {
    assert.equal(validateUsername('dinhthanh.dev').valid, true)
    assert.equal(validateUsername('minh_01-team').valid, true)

    assert.equal(validateUsername('ab').valid, false)
    assert.equal(validateUsername('UpperCase').valid, false)
    assert.equal(validateUsername('bad space').valid, false)
    assert.equal(validateUsername('admin').valid, false)
    assert.equal(validateUsername('root').valid, false)
    assert.equal(validateUsername('system_user').valid, false)
    assert.equal(validateUsername('support.bot').valid, false)
    assert.equal(validateUsername('kancrew').valid, false)
  })

  it('validates RFC-style email and enforces max length', () => {
    assert.equal(validateEmail('thanh.dd@kancrew.vn').valid, true)
    assert.equal(validateEmail('bad-email').valid, false)
    assert.equal(validateEmail('a@b').valid, false)
    assert.equal(validateEmail('').valid, false)
  })

  it('enforces password strength rules matching backend', () => {
    assert.equal(validatePassword('Password1').valid, true)
    assert.equal(validatePassword('short1A').valid, false)
    assert.equal(validatePassword('alllowercase1').valid, false)
    assert.equal(validatePassword('ALLUPPERCASE1').valid, false)
    assert.equal(validatePassword('NoDigitsHere').valid, false)
  })

  it('validates complete register form and collects per-field errors', () => {
    const bad = validateRegisterForm({
      username: 'admin_test',
      fullName: 'A',
      email: 'invalid',
      password: 'weak',
      confirmPassword: 'other',
    })
    assert.equal(bad.valid, false)
    assert.ok(bad.errors.username)
    assert.ok(bad.errors.fullName)
    assert.ok(bad.errors.email)
    assert.ok(bad.errors.password)
    assert.ok(bad.errors.confirmPassword)

    assert.equal(validateFullName('Đinh Đình Thành').valid, true)
    const ok = validateRegisterForm({
      username: 'thanh.dev',
      fullName: 'Đinh Đình Thành',
      email: 'Thanh@Kancrew.vn',
      password: 'Password123!',
      confirmPassword: 'Password123!',
    })
    assert.equal(ok.valid, true)
    assert.deepEqual(ok.errors, {})
  })
})
