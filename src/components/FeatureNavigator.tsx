import { useCallback, useEffect } from 'react'
import { ArrowDown, ArrowUp, CornerDownLeft } from 'lucide-react'
import { AnimatePresence, motion } from 'motion/react'
import { useNavigate } from 'react-router'

import { features } from '../data/content'
import { cx } from '../hooks/cx'
import { useReducedMotion, isTypingTarget } from '../hooks/useReducedMotion'
import { useStar } from '../hooks/useStar'

type Props = {
  selected: number
  onSelect: (index: number) => void
}

/**
 * Arrow-key, mouse and touch feature navigator. Arrow Up/Down changes the
 * selection, Enter opens the feature page, Escape returns to home. Keys are
 * ignored while the user types in the command input.
 */
export function FeatureNavigator({ selected, onSelect }: Props) {
  const navigate = useNavigate()
  const reduced = useReducedMotion()
  const { splashOpen } = useStar()
  const feature = features[selected]

  const move = useCallback(
    (delta: number) => {
      onSelect((selected + delta + features.length) % features.length)
    },
    [onSelect, selected],
  )

  const open = useCallback(
    (id = feature.id) => {
      navigate(`/features#${id}`)
    },
    [feature.id, navigate],
  )

  // Keys work anywhere on Home while the prompt is not focused.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (splashOpen || isTypingTarget(e) || e.defaultPrevented) return
      if (e.key === 'ArrowDown') {
        e.preventDefault()
        move(1)
      } else if (e.key === 'ArrowUp') {
        e.preventDefault()
        move(-1)
      } else if (e.key === 'Enter') {
        const target = e.target as HTMLElement | null
        // Only act when no link or button has focus; native activation wins there.
        if (target && typeof target.closest === 'function' && target.closest('a, button, [role="button"]')) return
        e.preventDefault()
        open()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [move, open, splashOpen])

  return (
    <aside
      className="feature-nav"
      aria-label="Feature navigator"
      onKeyDown={(e) => {
        // Keep navigation working while focus sits on a feature item.
        if (isTypingTarget(e) || splashOpen) return
        if (e.key === 'ArrowDown') {
          e.preventDefault()
          e.stopPropagation()
          move(1)
        } else if (e.key === 'ArrowUp') {
          e.preventDefault()
          e.stopPropagation()
          move(-1)
        } else if (e.key === 'Enter') {
          const target = e.target as HTMLElement
          if (target.hasAttribute('data-feature-item')) {
            e.preventDefault()
            e.stopPropagation()
            open()
          }
        }
      }}
    >
      <div className="feature-head">
        <span className="feature-head-title">WHY STAR / 5 USPs</span>
        <span className="feature-head-keys" aria-hidden="true">
          <ArrowUp size={12} />
          <ArrowDown size={12} /> SELECT
        </span>
      </div>

      <ul className="feature-list" role="listbox" aria-label="Product features" aria-activedescendant={`feature-opt-${feature.id}`}>
        {features.map((f, i) => {
          const active = i === selected
          return (
            <li key={f.id} role="presentation">
              <button
                id={`feature-opt-${f.id}`}
                type="button"
                role="option"
                aria-selected={active}
                data-feature-item
                data-active={active}
                className={cx('feature-item', active && 'feature-item--active')}
                onClick={() => onSelect(i)}
              >
                <span className="feature-num">{f.num}</span>
                <span className="feature-label">{f.label}</span>
                <span className="feature-marker" aria-hidden="true">
                  {active ? '\u25c4' : ''}
                </span>
              </button>
            </li>
          )
        })}
      </ul>

      <div className="feature-detail" aria-live="polite">
        <AnimatePresence mode="wait" initial={false}>
          <motion.div
            key={feature.id}
            initial={reduced ? false : { opacity: 0, y: 10 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduced ? undefined : { opacity: 0, y: -8 }}
            transition={{ duration: reduced ? 0 : 0.2, ease: 'easeOut' }}
          >
            <pre className="ascii-art feature-art" aria-label={`${feature.label} illustration`}>
              {feature.ascii}
            </pre>
            <p className="feature-kicker">{feature.kicker}</p>
            <h3 className="feature-title">{feature.label}</h3>
            <p className="feature-summary">{feature.summary}</p>
            <p className="feature-command">
              <span aria-hidden="true">$</span> {feature.command}
            </p>
          </motion.div>
        </AnimatePresence>
      </div>

      <div className="feature-actions">
        <button type="button" className="feature-open" onClick={() => open()}>
          OPEN FEATURE <CornerDownLeft size={13} aria-hidden="true" />
        </button>
        <div className="feature-pager">
          <button type="button" className="feature-arrow" onClick={() => move(-1)} aria-label="Previous feature">
            <ArrowUp size={15} />
          </button>
          <span className="feature-count" aria-hidden="true">
            {feature.num}/05
          </span>
          <button type="button" className="feature-arrow" onClick={() => move(1)} aria-label="Next feature">
            <ArrowDown size={15} />
          </button>
        </div>
      </div>
    </aside>
  )
}
