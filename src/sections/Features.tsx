import { useEffect } from 'react'
import { useLocation } from 'react-router'

import { PageShell } from '../components/PageShell'
import { StatusBadge } from '../components/StatusBadge'
import { features } from '../data/content'

export function Features() {
  const { hash } = useLocation()

  // Commands like "features files" land on /features#files: bring that card into view.
  useEffect(() => {
    if (!hash) return
    const id = hash.slice(1)
    const t = window.setTimeout(() => {
      document.getElementById(id)?.scrollIntoView({ behavior: 'smooth', block: 'start' })
    }, 120)
    return () => window.clearTimeout(t)
  }, [hash])

  return (
    <PageShell metaKey="features">
      <div className="notice" role="note">
        <span className="notice-tag">HONEST STATUS</span>
        <p>
          <b>BUILT · INTERNAL</b> means the feature is in the internal Android build, not a public release. <b>PLANNED</b> items are not built.
          <b>REQUIREMENT</b> and <b>DESIGN GOAL</b> items describe intent. This page changes as the application is built and verified.
        </p>
      </div>

      <div className="feature-cards">
        {features.map((f) => (
          <section key={f.id} id={f.id} className="feature-card" aria-labelledby={`feature-${f.id}-title`} tabIndex={-1}>
            <div className="feature-card-head">
              <span className="feature-card-num">{f.num}</span>
              <h2 id={`feature-${f.id}-title`} className="feature-card-title">
                {f.label}
              </h2>
              <code className="feature-card-cmd">$ {f.command}</code>
            </div>

            <div className="feature-card-body">
              <pre className="ascii-art feature-card-art" aria-label={`${f.label} illustration`}>
                {f.ascii}
              </pre>
              <div className="feature-card-text">
                <p className="feature-card-summary">{f.summary}</p>
                {f.description.map((p) => (
                  <p key={p} className="feature-card-p">
                    {p}
                  </p>
                ))}
              </div>
            </div>

            <ul className="point-list" aria-label={`${f.label} modules`}>
              {f.points.map((p) => (
                <li key={p.name} className="point">
                  <div className="point-head">
                    <span className="point-name">{p.name}</span>
                    <StatusBadge kind={p.kind}>{p.status}</StatusBadge>
                  </div>
                  <p className="point-detail">{p.detail}</p>
                </li>
              ))}
            </ul>
          </section>
        ))}
      </div>
    </PageShell>
  )
}
