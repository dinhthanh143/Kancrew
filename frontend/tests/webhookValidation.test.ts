import assert from 'node:assert/strict'
import { describe, it } from 'node:test'
import {
  validateCreateWebhookForm,
  validateWebhookUrl,
} from '../src/features/board/webhookValidation.ts'

describe('webhookValidation SSRF guard & form validation (M6.3)', () => {
  it('blocks localhost, private IP ranges, metadata IPs, and invalid protocols', () => {
    const blockedUrls = [
      'http://127.0.0.1:8080/hook',
      'http://localhost:8080/api',
      'https://10.0.0.15/webhook',
      'https://172.16.5.2/webhook',
      'https://192.168.1.50/webhook',
      'http://169.254.169.254/latest/meta-data/',
      'http://[::1]:8080/webhook',
      'https://user:pass@bot.zalo.example/hook',
      'ftp://bot.zalo.example/hook',
    ]

    for (const url of blockedUrls) {
      const res = validateWebhookUrl(url)
      assert.equal(res.valid, false, `Expected blocked URL: ${url}`)
    }

    assert.equal(validateWebhookUrl('https://bot.zalo.example/webhook/kc').valid, true)
    assert.equal(validateWebhookUrl('https://n8n.kancrew.vn/webhook/123').valid, true)
  })

  it('validates webhook form fields and non-empty event subscriptions', () => {
    const invalid = validateCreateWebhookForm({
      name: '',
      webhookUrl: 'http://127.0.0.1:8080/hook',
      events: [],
    })
    assert.equal(invalid.valid, false)
    assert.ok(invalid.errors.name)
    assert.ok(invalid.errors.webhookUrl)
    assert.ok(invalid.errors.events)

    const valid = validateCreateWebhookForm({
      name: 'Zalo PM Bot',
      webhookUrl: 'https://bot.zalo.example/webhook/kc',
      events: ['TASK_BLOCKED', 'WEEKLY_REPORT_READY'],
      signingSecret: 'whsec_test_123',
    })
    assert.equal(valid.valid, true)
    assert.deepEqual(valid.errors, {})
  })
})
