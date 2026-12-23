export type SafeInlineNode =
  | { type: 'text'; value: string }
  | { type: 'bold'; value: string }
  | { type: 'italic'; value: string }
  | { type: 'code'; value: string }
  | { type: 'link'; label: string; href: string }

export type SafeMarkdownBlock =
  | { type: 'heading'; level: 1 | 2 | 3; inlines: SafeInlineNode[] }
  | { type: 'list'; items: SafeInlineNode[][] }
  | { type: 'codeblock'; code: string }
  | { type: 'paragraph'; inlines: SafeInlineNode[] }

const SAFE_URL_PROTOCOLS = new Set(['http:', 'https:'])

/**
 * Allows only relative paths starting with "/" or http/https URLs.
 * Blocks javascript:, data:, vbscript:, and malformed schemes to prevent XSS.
 */
export function sanitizeMarkdownUrl(rawUrl: string): string | null {
  const trimmed = rawUrl.trim()
  if (!trimmed) return null
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) {
    return trimmed
  }
  try {
    const parsed = new URL(trimmed)
    return SAFE_URL_PROTOCOLS.has(parsed.protocol) ? parsed.toString() : null
  } catch {
    return null
  }
}

const INLINE_TOKEN_REGEX = /(\*\*[^*]+\*\*|\*[^*]+\*|`[^`]+`|\[[^\]]+\]\([^)]+\))/g

export function parseSafeInlines(line: string): SafeInlineNode[] {
  if (!line) return []
  const nodes: SafeInlineNode[] = []
  let lastIndex = 0

  for (const match of line.matchAll(INLINE_TOKEN_REGEX)) {
    const idx = match.index ?? 0
    if (idx > lastIndex) {
      nodes.push({ type: 'text', value: line.slice(lastIndex, idx) })
    }
    const token = match[0]
    if (token.startsWith('**') && token.endsWith('**')) {
      nodes.push({ type: 'bold', value: token.slice(2, -2) })
    } else if (token.startsWith('*') && token.endsWith('*')) {
      nodes.push({ type: 'italic', value: token.slice(1, -1) })
    } else if (token.startsWith('`') && token.endsWith('`')) {
      nodes.push({ type: 'code', value: token.slice(1, -1) })
    } else if (token.startsWith('[')) {
      const sep = token.indexOf('](')
      const label = token.slice(1, sep)
      const rawHref = token.slice(sep + 2, -1)
      const safeHref = sanitizeMarkdownUrl(rawHref)
      if (safeHref) {
        nodes.push({ type: 'link', label, href: safeHref })
      } else {
        nodes.push({ type: 'text', value: `${label} (${rawHref})` })
      }
    }
    lastIndex = idx + token.length
  }

  if (lastIndex < line.length) {
    nodes.push({ type: 'text', value: line.slice(lastIndex) })
  }
  return nodes
}

export function parseSafeMarkdown(markdown: string): SafeMarkdownBlock[] {
  if (!markdown || !markdown.trim()) return []
  const lines = markdown.replace(/\r\n/g, '\n').split('\n')
  const blocks: SafeMarkdownBlock[] = []

  let i = 0
  while (i < lines.length) {
    const line = lines[i]
    const trimmed = line.trim()

    if (!trimmed) {
      i++
      continue
    }

    if (trimmed.startsWith('```')) {
      const codeLines: string[] = []
      i++
      while (i < lines.length && !lines[i].trim().startsWith('```')) {
        codeLines.push(lines[i])
        i++
      }
      if (i < lines.length) i++
      blocks.push({ type: 'codeblock', code: codeLines.join('\n') })
      continue
    }

    const headingMatch = /^(#{1,3})\s+(.+)$/.exec(trimmed)
    if (headingMatch) {
      const level = headingMatch[1].length as 1 | 2 | 3
      blocks.push({ type: 'heading', level, inlines: parseSafeInlines(headingMatch[2]) })
      i++
      continue
    }

    if (/^[-*]\s+/.test(trimmed)) {
      const items: SafeInlineNode[][] = []
      while (i < lines.length && /^[-*]\s+/.test(lines[i].trim())) {
        items.push(parseSafeInlines(lines[i].trim().replace(/^[-*]\s+/, '')))
        i++
      }
      blocks.push({ type: 'list', items })
      continue
    }

    const paraLines: string[] = []
    while (
      i < lines.length &&
      lines[i].trim() &&
      !lines[i].trim().startsWith('```') &&
      !/^#{1,3}\s+/.test(lines[i].trim()) &&
      !/^[-*]\s+/.test(lines[i].trim())
    ) {
      paraLines.push(lines[i].trim())
      i++
    }
    blocks.push({ type: 'paragraph', inlines: parseSafeInlines(paraLines.join(' ')) })
  }

  return blocks
}
