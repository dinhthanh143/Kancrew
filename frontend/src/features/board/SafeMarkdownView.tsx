import { Fragment } from 'react'
import { parseSafeMarkdown, type SafeInlineNode } from './safeMarkdown'

function renderInlines(nodes: SafeInlineNode[]) {
  return nodes.map((node, idx) => {
    switch (node.type) {
      case 'bold':
        return (
          <strong key={idx} className="font-bold text-[#2C1E16]">
            {node.value}
          </strong>
        )
      case 'italic':
        return (
          <em key={idx} className="italic">
            {node.value}
          </em>
        )
      case 'code':
        return (
          <code
            key={idx}
            className="font-mono-code text-[11px] px-1 py-0.5 rounded bg-[#EFE6D5] text-[#5D4037] border border-[#E6DAC6]"
          >
            {node.value}
          </code>
        )
      case 'link':
        return (
          <a
            key={idx}
            href={node.href}
            target="_blank"
            rel="noopener noreferrer"
            className="text-[#B45309] underline hover:text-[#92400E]"
          >
            {node.label}
          </a>
        )
      default:
        return <Fragment key={idx}>{node.value}</Fragment>
    }
  })
}

export function SafeMarkdown({ content }: { content: string }) {
  const blocks = parseSafeMarkdown(content)
  if (blocks.length === 0) {
    return <p className="text-xs italic text-[#9A8674]">Chưa có mô tả.</p>
  }

  return (
    <div className="space-y-2 text-xs text-[#2C1E16] leading-relaxed">
      {blocks.map((block, idx) => {
        switch (block.type) {
          case 'heading': {
            const cls =
              block.level === 1
                ? 'text-sm font-bold text-[#2C1E16]'
                : block.level === 2
                  ? 'text-xs font-bold text-[#2C1E16]'
                  : 'text-xs font-semibold text-[#5D4037]'
            return (
              <p key={idx} className={cls}>
                {renderInlines(block.inlines)}
              </p>
            )
          }
          case 'list':
            return (
              <ul key={idx} className="list-disc pl-4 space-y-1">
                {block.items.map((item, itemIdx) => (
                  <li key={itemIdx}>{renderInlines(item)}</li>
                ))}
              </ul>
            )
          case 'codeblock':
            return (
              <pre
                key={idx}
                className="font-mono-code text-[11px] p-2.5 rounded-lg bg-[#2C1E16] text-[#FDF8F0] overflow-x-auto"
              >
                <code>{block.code}</code>
              </pre>
            )
          default:
            return <p key={idx}>{renderInlines(block.inlines)}</p>
        }
      })}
    </div>
  )
}
