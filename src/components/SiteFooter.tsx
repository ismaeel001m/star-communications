import { brand } from '../data/content'
import { useStar } from '../hooks/useStar'
import { Logo } from './Logo'

/** Slim footer bar: logo, tagline, creator and the CRT effects switch. */
export function SiteFooter() {
  const { fx, toggleFx } = useStar()
  return (
    <footer className="site-foot">
      <div className="site-foot-brand">
        <Logo decorative className="site-foot-logo" />
        <span className="site-foot-name">{brand.name}</span>
      </div>
      <span className="site-foot-tag">{brand.tagline}</span>
      <span className="site-foot-meta">CREATED BY {brand.creator}</span>
      <button type="button" className="foot-btn" onClick={toggleFx} aria-pressed={fx} title="Toggle scanlines, flicker and glow">
        CRT FX: {fx ? 'ON' : 'OFF'}
      </button>
    </footer>
  )
}
