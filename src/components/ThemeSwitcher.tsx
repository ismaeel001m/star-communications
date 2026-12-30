import { themes, useStar } from '../hooks/useStar'

/** Three-way theme control: Orange CRT (default), Green CRT, White CRT. */
export function ThemeSwitcher({ compact = false }: { compact?: boolean }) {
  const { theme, setTheme } = useStar()
  return (
    <div className={compact ? 'theme-switch theme-switch--compact' : 'theme-switch'} role="radiogroup" aria-label="Terminal theme">
      {themes.map((t) => (
        <button
          key={t.id}
          type="button"
          role="radio"
          aria-checked={theme === t.id}
          aria-label={t.name}
          title={t.name}
          onClick={() => setTheme(t.id)}
          className="theme-btn"
          data-active={theme === t.id}
        >
          <span className="theme-swatch" style={{ background: t.swatch }} aria-hidden="true" />
          <span className="theme-label">{t.label}</span>
        </button>
      ))}
    </div>
  )
}
