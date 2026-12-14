import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import {
  DEFAULT_TOAST_DURATION_MS,
  ERROR_TOAST_DURATION_MS,
  MAX_VISIBLE_TOASTS,
  createToastItem,
  dismissToast,
  enqueueToast,
  notify,
  subscribeToast,
} from '../src/lib/toastBus.ts'

describe('toastBus state helpers & pub/sub', () => {
  it('creates toast items with sensible defaults by variant', () => {
    const infoToast = createToastItem({ variant: 'info', title: 'Đã lưu' })
    const errToast = createToastItem({ variant: 'error', title: 'Lỗi kết nối', description: 'Thử lại sau' })

    assert.ok(infoToast.id.length > 0)
    assert.equal(infoToast.durationMs, DEFAULT_TOAST_DURATION_MS)
    assert.equal(errToast.durationMs, ERROR_TOAST_DURATION_MS)
    assert.equal(errToast.description, 'Thử lại sau')
  })

  it('caps visible toasts to MAX_VISIBLE_TOASTS keeping newest items', () => {
    let list: ReturnType<typeof createToastItem>[] = []
    for (let i = 1; i <= MAX_VISIBLE_TOASTS + 2; i++) {
      list = enqueueToast(list, createToastItem({ variant: 'success', title: `Toast ${i}` }))
    }

    assert.equal(list.length, MAX_VISIBLE_TOASTS)
    assert.equal(list[0].title, 'Toast 3')
    assert.equal(list[list.length - 1].title, `Toast ${MAX_VISIBLE_TOASTS + 2}`)
  })

  it('dismisses only the targeted toast by id', () => {
    const t1 = createToastItem({ variant: 'info', title: 'One' })
    const t2 = createToastItem({ variant: 'warning', title: 'Two' })
    const updated = dismissToast([t1, t2], t1.id)

    assert.equal(updated.length, 1)
    assert.equal(updated[0].id, t2.id)
  })

  it('delivers imperative notify events to active subscribers and stops after unsubscribe', () => {
    const received: string[] = []
    const unsubscribe = subscribeToast((item) => {
      received.push(`${item.variant}:${item.title}`)
    })

    notify.success('Tạo project thành công')
    notify.error('Không có quyền')
    unsubscribe()
    notify.info('Ignored after unsubscribe')

    assert.deepEqual(received, ['success:Tạo project thành công', 'error:Không có quyền'])
  })
})
