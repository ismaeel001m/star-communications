import { Compass, Cpu, Layers, Shield, User } from 'lucide-react'

import { BrandMark } from '../components/BrandMark'
import { PageShell } from '../components/PageShell'
import { StatusBadge } from '../components/StatusBadge'
import { aboutCopy, brand, productTech, roadmap, siteTech } from '../data/content'

export function About() {
  return (
    <PageShell metaKey="about">
      <section className="about-hero" aria-labelledby="about-hero-title">
        <BrandMark className="about-logo" decorative={false} />
        <div className="about-hero-copy">
          <p className="about-kicker">OFFICIAL PRODUCT SITE / BUILD {brand.version}</p>
          <h2 id="about-hero-title" className="about-hero-title">
            {brand.tagline}
          </h2>
          <p className="about-hero-text">
            {brand.name} is a local-first communication product in development. Its purpose is simple: let nearby devices exchange messages and
            files without the internet or a central server.
          </p>
          <p className="about-creator">
            <User size={14} aria-hidden="true" /> CREATED BY <b>{brand.creator}</b>
          </p>
        </div>
      </section>

      <div className="about-grid">
        <section className="panel" aria-labelledby="vision-title">
          <h2 id="vision-title" className="panel-title">
            <Compass size={15} aria-hidden="true" /> VISION
          </h2>
          <p className="panel-text">{aboutCopy.vision}</p>
        </section>
        <section className="panel" aria-labelledby="mission-title">
          <h2 id="mission-title" className="panel-title">
            <Layers size={15} aria-hidden="true" /> MISSION
          </h2>
          <p className="panel-text">{aboutCopy.mission}</p>
        </section>
      </div>

      <div className="about-grid">
        <section className="panel" aria-labelledby="offline-title">
          <h2 id="offline-title" className="panel-title">
            OFFLINE-FIRST PHILOSOPHY
          </h2>
          {aboutCopy.offlineFirst.map((p) => (
            <p key={p} className="panel-text">
              {p}
            </p>
          ))}
        </section>
        <section className="panel" aria-labelledby="privacy-title">
          <h2 id="privacy-title" className="panel-title">
            <Shield size={15} aria-hidden="true" /> PRIVACY-FIRST APPROACH
          </h2>
          {aboutCopy.privacyFirst.map((p) => (
            <p key={p} className="panel-text">
              {p}
            </p>
          ))}
        </section>
      </div>

      <section className="panel" aria-labelledby="tech-title">
        <h2 id="tech-title" className="panel-title">
          <Cpu size={15} aria-hidden="true" /> TECHNOLOGIES
        </h2>
        <div className="tech-groups">
          <div>
            <h3 className="tech-label">THIS WEBSITE</h3>
            <ul className="tag-list">
              {siteTech.map((t) => (
                <li key={t} className="tag">
                  {t}
                </li>
              ))}
            </ul>
          </div>
          <div>
            <h3 className="tech-label">PRODUCT TARGETS</h3>
            <ul className="tag-list">
              {productTech.map((t) => (
                <li key={t} className="tag">
                  {t}
                </li>
              ))}
            </ul>
          </div>
        </div>
      </section>

      <section className="panel" aria-labelledby="roadmap-title">
        <h2 id="roadmap-title" className="panel-title">
          DEVELOPMENT ROADMAP
        </h2>
        <ol className="roadmap">
          {roadmap.map((r) => (
            <li key={r.phase} className="roadmap-item">
              <span className="roadmap-phase">{r.phase}</span>
              <div className="roadmap-copy">
                <h3 className="roadmap-title">{r.title}</h3>
                <p className="roadmap-detail">{r.detail}</p>
              </div>
              <StatusBadge kind={r.kind}>{r.status}</StatusBadge>
            </li>
          ))}
        </ol>
        <p className="panel-note">Roadmap items are plans, not release dates. They change as the work is verified.</p>
      </section>
    </PageShell>
  )
}
