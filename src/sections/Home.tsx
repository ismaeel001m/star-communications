import { useCallback, useRef, useState } from 'react'
import { ArrowRight, Shield, WifiOff } from 'lucide-react'
import { Link, useLocation, useNavigate } from 'react-router'

import { executeCommand } from '../commands/commandHandlers'
import { BrandMark } from '../components/BrandMark'
import { CommandInput } from '../components/CommandInput'
import { FeatureNavigator } from '../components/FeatureNavigator'
import { TerminalOutput, type EntryKind, type TerminalEntry } from '../components/TerminalOutput'
import { TerminalWindow } from '../components/TerminalWindow'
import { bootLines, brand } from '../data/content'
import { useStar } from '../hooks/useStar'

const HISTORY_KEY = 'star.history'

function loadHistory(): string[] {
  try {
    const raw = JSON.parse(window.localStorage.getItem(HISTORY_KEY) ?? '[]')
    return Array.isArray(raw) ? raw.filter((x): x is string => typeof x === 'string').slice(-40) : []
  } catch {
    return []
  }
}

function saveHistory(list: string[]) {
  try {
    window.localStorage.setItem(HISTORY_KEY, JSON.stringify(list.slice(-40)))
  } catch {
    // Storage blocked: history works for this visit only.
  }
}

function bootEntries(): TerminalEntry[] {
  return bootLines.map((text, i) => {
    let kind: EntryKind = 'boot'
    if (i === 0) kind = 'accent'
    else if (i === 1) kind = 'muted'
    else if (i === 7 || i === 8) kind = 'accent'
    else if (i === 10) kind = 'muted'
    return { id: `boot-${i}`, kind, text, animate: true, order: i }
  })
}

export function Home() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const { theme, setTheme, fx, setFx, replayIntro } = useStar()

  const [entries, setEntries] = useState<TerminalEntry[]>(() => bootEntries())
  const [history, setHistory] = useState<string[]>(() => loadHistory())
  const [selected, setSelected] = useState(0)
  const idRef = useRef(0)

  const nextId = () => `line-${++idRef.current}`

  const onSubmit = useCallback(
    (raw: string) => {
      const input = raw.trim()
      if (!input) return

      setHistory((prev) => {
        const next = [...prev, input].slice(-40)
        saveHistory(next)
        return next
      })

      const result = executeCommand(input, {
        route: pathname,
        theme,
        fx,
        navigate,
        setTheme,
        setFx,
        replayIntro,
      })

      if (result.reset) {
        setEntries([])
        return
      }

      const echo: TerminalEntry = { id: nextId(), kind: 'input', text: input }
      const lines: TerminalEntry[] = result.lines.map((l) => ({
        id: nextId(),
        kind: (l.kind ?? 'output') as EntryKind,
        text: l.text,
      }))
      setEntries((prev) => [...prev, echo, ...lines])
    },
    [fx, navigate, pathname, replayIntro, setFx, setTheme, theme],
  )

  return (
    <div className="home">
      <TerminalWindow
        title="STAR://HOME / TTY-01"
        statusLine={
          <>
            <span>SESSION: LOCAL</span>
            <span>STATUS: {brand.systemStatus}</span>
            <span className="hide-sm">MODE: {brand.networkMode}</span>
            <span className="hide-sm">PRIVACY: {brand.privacy}</span>
          </>
        }
      >
        <div className="term-grid">
          <div className="term-main">
            <TerminalOutput entries={entries} />
            <CommandInput prompt="STAR://HOME >" history={history} onSubmit={onSubmit} />
          </div>
          <FeatureNavigator selected={selected} onSelect={setSelected} />
        </div>
      </TerminalWindow>

      <section className="home-intro" aria-labelledby="home-intro-title">
        <div className="intro-brand">
          <BrandMark className="intro-logo" />
          <div>
            <h2 id="home-intro-title" className="intro-tagline">
              {brand.tagline}
            </h2>
            <p className="intro-copy">
              STAR COMMUNICATIONS is a local-first communication app for nearby devices. It is designed to exchange messages and files without the
              internet or a central messaging server.
            </p>
            <p className="intro-note">
              This site is the official product site. It does not run a messaging engine, and it does not connect to your network.
            </p>
          </div>
        </div>

        <div className="intro-cards">
          <article className="info-card">
            <WifiOff size={18} aria-hidden="true" />
            <h3>OFFLINE BY DESIGN</h3>
            <p>No internet path. No central relay. Nearby devices talk over the local network.</p>
          </article>
          <article className="info-card">
            <Shield size={18} aria-hidden="true" />
            <h3>PRIVACY FIRST</h3>
            <p>Local storage by default. Encryption and device authentication are core requirements.</p>
          </article>
          <article className="info-card">
            <ArrowRight size={18} aria-hidden="true" />
            <h3>STATUS, NOT PROMISES</h3>
            <p>Every module shows its real status: built internal, planned or requirement. Nothing is called public until it is verified and released.</p>
          </article>
        </div>

        <div className="intro-actions">
          <Link to="/features" className="btn-line">
            EXPLORE FEATURES <ArrowRight size={14} aria-hidden="true" />
          </Link>
          <Link to="/about" className="btn-line btn-line--ghost">
            ABOUT THE PROJECT
          </Link>
        </div>
      </section>
    </div>
  )
}
