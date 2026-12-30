import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react'
import { prefersReducedMotion } from './useReducedMotion'

export type ThemeId = 'orange' | 'green' | 'white'

export const themes: { id: ThemeId; label: string; name: string; swatch: string }[] = [
  { id: 'orange', label: 'ORANGE', name: 'ORANGE CRT', swatch: '#ff9f1c' },
  { id: 'green', label: 'GREEN', name: 'GREEN CRT', swatch: '#4dff88' },
  { id: 'white', label: 'WHITE', name: 'WHITE CRT', swatch: '#f4f1ea' },
]

const THEME_KEY = 'star.theme'
const FX_KEY = 'star.fx'
const INTRO_KEY = 'star.intro.seen'

function readString(key: string): string | null {
  try {
    return window.localStorage.getItem(key)
  } catch {
    return null
  }
}

function write(key: string, value: string) {
  try {
    window.localStorage.setItem(key, value)
  } catch {
    // Storage can be blocked. The setting still lasts for this visit.
  }
}

export function isThemeId(value: string | null): value is ThemeId {
  return value === 'orange' || value === 'green' || value === 'white'
}

type StarState = {
  theme: ThemeId
  setTheme: (theme: ThemeId) => void
  fx: boolean
  setFx: (on: boolean) => void
  toggleFx: () => void
  splashOpen: boolean
  /** First visit shows the intro. Replay opens it again without touching the flag. */
  finishSplash: () => void
  replayIntro: () => void
}

const StarCtx = createContext<StarState | null>(null)

export function StarProvider({ children }: { children: ReactNode }) {
  const [theme, setThemeState] = useState<ThemeId>(() => {
    const saved = readString(THEME_KEY)
    return isThemeId(saved) ? saved : 'orange'
  })
  const [fx, setFxState] = useState<boolean>(() => readString(FX_KEY) !== 'off')
  // With reduced motion, skip the opening splash on first load so it never
  // hides the page. Replay still opens it as a static screen.
  const [splashOpen, setSplashOpen] = useState<boolean>(() => readString(INTRO_KEY) !== '1' && !prefersReducedMotion())

  useEffect(() => {
    document.documentElement.dataset.theme = theme
    write(THEME_KEY, theme)
  }, [theme])

  useEffect(() => {
    document.documentElement.dataset.fx = fx ? 'on' : 'off'
    write(FX_KEY, fx ? 'on' : 'off')
  }, [fx])

  const setTheme = useCallback((next: ThemeId) => setThemeState(next), [])
  const setFx = useCallback((on: boolean) => setFxState(on), [])
  const toggleFx = useCallback(() => setFxState((v) => !v), [])
  const finishSplash = useCallback(() => {
    write(INTRO_KEY, '1')
    setSplashOpen(false)
  }, [])
  const replayIntro = useCallback(() => setSplashOpen(true), [])

  const value = useMemo(
    () => ({ theme, setTheme, fx, setFx, toggleFx, splashOpen, finishSplash, replayIntro }),
    [theme, setTheme, fx, setFx, toggleFx, splashOpen, finishSplash, replayIntro],
  )
  return <StarCtx.Provider value={value}>{children}</StarCtx.Provider>
}

export function useStar() {
  const value = useContext(StarCtx)
  if (!value) throw new Error('useStar must be used inside StarProvider')
  return value
}
