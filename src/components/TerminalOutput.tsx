import { useEffect, useRef } from 'react'
import { cx } from '../hooks/cx'

export type EntryKind = 'boot' | 'input' | 'output' | 'error' | 'success' | 'muted' | 'accent'

export type TerminalEntry = {
  id: string
  kind: EntryKind
  text: string
  /** Play the short line reveal (used for the boot text). */
  animate?: boolean
  /** Position in the boot sequence, used for the reveal delay. */
  order?: number
}

/** Scrolls to the newest line whenever an entry arrives. */
export function TerminalOutput({ entries, prompt = 'STAR://HOME >' }: { entries: TerminalEntry[]; prompt?: string }) {
  const ref = useRef<HTMLDivElement>(null)

  useEffect(() => {
    const el = ref.current
    if (el) el.scrollTop = el.scrollHeight
  }, [entries])

  return (
    <div ref={ref} className="term-output scroll-star" role="log" aria-live="polite" aria-label="Terminal output" tabIndex={0}>
      {entries.map((entry) =>
        entry.kind === 'input' ? (
          <div key={entry.id} className="term-line term-line--input">
            <span className="term-prompt" aria-hidden="true">
              {prompt}
            </span>{' '}
            <span className="term-echo">{entry.text}</span>
          </div>
        ) : (
          <div
            key={entry.id}
            className={cx(
              'term-line',
              entry.animate && 'term-boot',
              entry.kind === 'error' && 'term-line--error',
              entry.kind === 'success' && 'term-line--success',
              entry.kind === 'muted' && 'term-line--muted',
              entry.kind === 'accent' && 'term-line--accent',
              entry.animate && 'term-reveal',
            )}
            style={entry.animate ? { animationDelay: `${Math.min(entry.order ?? 0, 14) * 0.085}s` } : undefined}
          >
            {entry.text || '\u00a0'}
          </div>
        ),
      )}
    </div>
  )
}
