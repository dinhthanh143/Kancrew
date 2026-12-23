import { describe, it } from 'node:test'
import assert from 'node:assert/strict'
import { parseSafeMarkdown, sanitizeMarkdownUrl } from '../src/features/board/safeMarkdown.ts'
import { applyOptimisticTaskMove, validateBlockedReason } from '../src/features/board/boardOptimistic.ts'
import type { KanbanColumn, TaskCard } from '../src/types/kancrew.ts'

describe('XSS-safe Markdown parser (M3.4)', () => {
  it('blocks javascript/data/vbscript URLs and allows http/https/relative paths', () => {
    assert.equal(sanitizeMarkdownUrl('javascript:alert(1)'), null)
    assert.equal(sanitizeMarkdownUrl('data:text/html,<script>alert(1)</script>'), null)
    assert.equal(sanitizeMarkdownUrl('vbscript:msgbox(1)'), null)
    assert.equal(sanitizeMarkdownUrl('https://kancrew.vn/docs'), 'https://kancrew.vn/docs')
    assert.equal(sanitizeMarkdownUrl('/projects/1/board'), '/projects/1/board')
  })

  it('keeps raw HTML tags as plain escaped text AST nodes and parses safe markdown', () => {
    const blocks = parseSafeMarkdown(
      '# Title <img src=x onerror=alert(1)>\n- **Bold** item [bad](javascript:alert(1)) and [ok](https://kancrew.vn)',
    )
    assert.equal(blocks.length, 2)
    assert.equal(blocks[0].type, 'heading')
    assert.equal(blocks[1].type, 'list')
    if (blocks[1].type === 'list') {
      const nodes = blocks[1].items[0]
      assert.equal(nodes.some((n) => n.type === 'link' && n.href === 'https://kancrew.vn/'), true)
      assert.equal(nodes.some((n) => n.type === 'link' && n.href.includes('javascript')), false)
    }
  })
})

describe('Kanban optimistic move, rollback & blocked validation (M3.4)', () => {
  const cols: KanbanColumn[] = [
    { id: 'col-todo', projectId: 'p1', name: 'To Do', position: 0, wipLimit: 5, isDoneColumn: false },
    { id: 'col-done', projectId: 'p1', name: 'Done', position: 1, wipLimit: null, isDoneColumn: true },
  ]
  const baseTasks: TaskCard[] = [
    {
      id: 't1',
      projectId: 'p1',
      columnId: 'col-todo',
      taskKey: 'KC-01',
      title: 'Card 1',
      description: '',
      priority: 'HIGH',
      position: 0,
      isBlocked: false,
      createdByAi: false,
      movedToColumnAt: '2026-12-20T00:00:00.000Z',
      completedAt: null,
      subtasks: [],
      comments: [],
    },
  ]

  it('sets completedAt and updates movedToColumnAt when moved into Done column and clears when moved out', () => {
    const movedIn = applyOptimisticTaskMove(baseTasks, cols, 't1', 'col-done', 0, '2026-12-24T05:00:00.000Z')
    assert.equal(movedIn[0].columnId, 'col-done')
    assert.equal(movedIn[0].movedToColumnAt, '2026-12-24T05:00:00.000Z')
    assert.equal(movedIn[0].completedAt, '2026-12-24T05:00:00.000Z')

    const movedOut = applyOptimisticTaskMove(movedIn, cols, 't1', 'col-todo', 0, '2026-12-24T06:00:00.000Z')
    assert.equal(movedOut[0].columnId, 'col-todo')
    assert.equal(movedOut[0].completedAt, null)
  })

  it('requires at least 5 characters for blockedReason', () => {
    assert.ok(validateBlockedReason(true, 'abc'))
    assert.equal(validateBlockedReason(true, 'Waiting for backend API'), null)
    assert.equal(validateBlockedReason(false, ''), null)
  })
})
