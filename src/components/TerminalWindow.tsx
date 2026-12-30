import type { ReactNode } from 'react'
import { cx } from '../hooks/cx'

type Props = {
  title: string
  children: ReactNode
  className?: string
  /** Small line under the window content. */
  statusLine?: ReactNode
}

/** A retro terminal window with a title bar and decorative window controls. */
export function TerminalWindow({ title, children, className, statusLine }: Props) {
  return (
    <section className={cx('term-window', className)} aria-label={title}>
      <div className="term-titlebar">
        <span className="term-dots" aria-hidden="true">
          <i />
          <i />
          <i />
        </span>
        <span className="term-title">
          <span className="term-title-mark" aria-hidden="true">
            &#9635;
          </span>{' '}
          {title}
        </span>
        <span className="term-controls" aria-hidden="true">
          <span>&#9472;</span>
          <span>&#9633;</span>
          <span>&#10005;</span>
        </span>
      </div>
      {children}
      {statusLine && <div className="term-statusline">{statusLine}</div>}
    </section>
  )
}
