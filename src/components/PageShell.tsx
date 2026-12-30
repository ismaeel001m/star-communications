import type { ReactNode } from 'react'
import { ArrowLeft } from 'lucide-react'
import { Link } from 'react-router'

import { sectionMeta } from '../data/content'

type MetaKey = keyof typeof sectionMeta

/** Shared frame for the Features, Network, Security, Download and About pages. */
export function PageShell({ metaKey, children }: { metaKey: MetaKey; children: ReactNode }) {
  const meta = sectionMeta[metaKey]
  return (
    <article className="page" aria-labelledby="page-title">
      <header className="page-head">
        <p className="page-route">
          <span className="page-route-main">{meta.route}</span>
          <span aria-hidden="true"> /// </span>
          <span className="page-route-sub">{meta.kicker}</span>
        </p>
        <h1 id="page-title" className="page-title">
          {meta.title}
          <span className="page-cursor" aria-hidden="true" />
        </h1>
        <p className="page-lead">{meta.lead}</p>
      </header>
      <div className="page-body">{children}</div>
      <div className="page-back">
        <Link to="/" className="page-back-link">
          <ArrowLeft size={14} aria-hidden="true" /> BACK TO TERMINAL
        </Link>
        <span className="page-back-hint" aria-hidden="true">
          ESC / HOME
        </span>
      </div>
    </article>
  )
}
