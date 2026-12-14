import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import {
  evaluatePasswordStrength,
  parseSessionDeviceLabel,
} from '../src/features/auth/passwordStrength.ts'

describe('evaluatePasswordStrength', () => {
  it('flags empty or short passwords as weak', () => {
    const empty = evaluatePasswordStrength('')
    assert.equal(empty.score, 0)
    assert.equal(empty.isValidPolicy, false)

    const short = evaluatePasswordStrength('Ab1!')
    assert.equal(short.rules.minLength, false)
    assert.equal(short.isValidPolicy, false)
    assert.equal(short.level, 'weak')
  })

  it('requires lowercase, uppercase, and digit to satisfy base policy', () => {
    const noUpper = evaluatePasswordStrength('password123')
    assert.equal(noUpper.rules.hasUpper, false)
    assert.equal(noUpper.isValidPolicy, false)

    const noDigit = evaluatePasswordStrength('PasswordOnly')
    assert.equal(noDigit.rules.hasDigit, false)
    assert.equal(noDigit.isValidPolicy, false)

    const validMedium = evaluatePasswordStrength('Password1')
    assert.equal(validMedium.isValidPolicy, true)
    assert.equal(validMedium.level, 'medium')
  })

  it('rates long passwords with symbols as strong', () => {
    const strong = evaluatePasswordStrength('KancrewWoody#2026!')
    assert.equal(strong.isValidPolicy, true)
    assert.equal(strong.rules.hasSpecial, true)
    assert.equal(strong.rules.longLength, true)
    assert.equal(strong.level, 'strong')
    assert.equal(strong.score, 4)
  })
})

describe('parseSessionDeviceLabel', () => {
  it('identifies desktop and mobile browsers cleanly', () => {
    assert.equal(
      parseSessionDeviceLabel('Mozilla/5.0 (Windows NT 10.0; Win64; x64) Chrome/131.0.0.0 Safari/537.36'),
      'Chrome trên Windows',
    )
    assert.equal(
      parseSessionDeviceLabel('Mozilla/5.0 (iPhone; CPU iPhone OS 18_0 like Mac OS X) AppleWebKit Safari/604.1'),
      'Safari trên iPhone/iOS',
    )
    assert.equal(
      parseSessionDeviceLabel('Mozilla/5.0 (X11; Linux x86_64; rv:132.0) Gecko/20100101 Firefox/132.0'),
      'Firefox trên Linux',
    )
  })

  it('falls back safely for empty or unknown user agents', () => {
    assert.equal(parseSessionDeviceLabel(''), 'Thiết bị không xác định')
    assert.equal(parseSessionDeviceLabel(null), 'Thiết bị không xác định')
  })
})
