import type { ReactNode } from 'react'

import type { StatusKind } from '../data/content'

/** Small status chip. Kinds: built, planned, limit, requirement, design. */
export function StatusBadge({ kind, children }: { kind: StatusKind; children: ReactNode }) {
  return (
    <span className="status-badge" data-kind={kind}>
      {children}
    </span>
  )
}
