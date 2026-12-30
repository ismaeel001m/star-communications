import { useEffect, useState } from 'react'
import { Menu, RotateCcw, X } from 'lucide-react'
import { Link, NavLink, useLocation, useNavigate } from 'react-router'

import { cx } from '../hooks/cx'
import { useStar } from '../hooks/useStar'
import { Logo } from './Logo'
import { ThemeSwitcher } from './ThemeSwitcher'

const links = [
  { label: 'HOME', to: '/' },
  { label: 'FEATURES', to: '/features' },
  { label: 'NETWORK', to: '/network' },
  { label: 'SECURITY', to: '/security' },
  { label: 'DOWNLOAD', to: '/download' },
  { label: 'ABOUT', to: '/about' },
]

export function SiteHeader() {
  const [menuOpen, setMenuOpen] = useState(false)
  const { replayIntro, splashOpen } = useStar()
  const { pathname } = useLocation()
  const navigate = useNavigate()

  useEffect(() => {
    setMenuOpen(false)
  }, [pathname])

  useEffect(() => {
    if (splashOpen) setMenuOpen(false)
  }, [splashOpen])

  const replay = () => {
    setMenuOpen(false)
    if (pathname !== '/') navigate('/')
    replayIntro()
  }

  return (
    <header className="site-head">
      <Link to="/" className="site-brand" aria-label="STAR COMMUNICATIONS home">
        <Logo decorative eager className="site-brand-logo" />
        <span className="site-brand-copy">
          <span className="site-brand-name">STAR COMMUNICATIONS</span>
          <span className="site-brand-sub">LOCAL-FIRST LINK / TTY-01</span>
        </span>
      </Link>

      <nav className="site-nav" aria-label="Main">
        {links.map((l) => (
          <NavLink key={l.to} to={l.to} end={l.to === '/'} className={({ isActive }) => cx('site-link', isActive && 'site-link--active')}>
            {l.label}
          </NavLink>
        ))}
      </nav>

      <div className="site-tools">
        <ThemeSwitcher />
        <button type="button" className="icon-btn" onClick={replay} aria-label="Replay opening sequence" title="REPLAY INTRO">
          <RotateCcw size={15} aria-hidden="true" />
        </button>
        <button
          type="button"
          className="icon-btn menu-btn"
          onClick={() => setMenuOpen((v) => !v)}
          aria-expanded={menuOpen}
          aria-controls="star-mobile-nav"
          aria-label={menuOpen ? 'Close menu' : 'Open menu'}
        >
          {menuOpen ? <X size={17} aria-hidden="true" /> : <Menu size={17} aria-hidden="true" />}
        </button>
      </div>

      {menuOpen && (
        <nav id="star-mobile-nav" className="mobile-nav" aria-label="Mobile main">
          {links.map((l) => (
            <NavLink
              key={l.to}
              to={l.to}
              end={l.to === '/'}
              onClick={() => setMenuOpen(false)}
              className={({ isActive }) => cx('mobile-link', isActive && 'mobile-link--active')}
            >
              <span aria-hidden="true">{'\u25b8'}</span> {l.label}
            </NavLink>
          ))}
        </nav>
      )}
    </header>
  )
}
