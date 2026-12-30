import { useCallback, useEffect, useRef, useState } from 'react'
import gsap from 'gsap'
import { motion } from 'motion/react'

import { brand, intro } from '../data/content'
import { useReducedMotion } from '../hooks/useReducedMotion'
import { useStar } from '../hooks/useStar'
import { Logo } from './Logo'

/**
 * Full-screen opening: power-on line, logo reveal, system init messages and a
 * pixel progress bar. Skippable at any time. With reduced motion, everything
 * is shown at once and the enter button is available immediately.
 */
export function SplashScreen() {
  const { finishSplash } = useStar()
  const reduced = useReducedMotion()
  const rootRef = useRef<HTMLDivElement>(null)
  const logoRef = useRef<HTMLDivElement>(null)
  const enterRef = useRef<HTMLButtonElement>(null)
  const barRef = useRef<HTMLDivElement>(null)
  const [ready, setReady] = useState(false)
  const finished = useRef(false)

  const enter = useCallback(() => {
    if (finished.current) return
    finished.current = true
    finishSplash()
  }, [finishSplash])

  // Lock page scroll while the splash is open.
  useEffect(() => {
    const prev = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    return () => {
      document.body.style.overflow = prev
    }
  }, [])

  // GSAP timeline for the opening sequence.
  useEffect(() => {
    const root = rootRef.current
    if (!root) return
    if (reduced) {
      root.querySelectorAll<HTMLElement>('.splash-anim').forEach((el) => {
        el.style.opacity = '1'
        el.style.transform = 'none'
        el.style.filter = 'none'
      })
      if (barRef.current) barRef.current.style.width = '100%'
      setReady(true)
      return
    }

    const ctx = gsap.context(() => {
      const tl = gsap.timeline({ defaults: { ease: 'power2.out' }, onComplete: () => setReady(true) })

      // Stage 1: power on.
      tl.fromTo('.splash-power', { scaleX: 0, opacity: 0.95 }, { scaleX: 1, duration: 0.34, ease: 'power2.inOut' })
        .to('.splash-power', { opacity: 0, duration: 0.16 }, '+=0.05')

        // Stage 2: logo reveal. No skew or stretch: the mark keeps its shape.
        .fromTo(
          logoRef.current,
          { opacity: 0, scale: 0.93, filter: 'brightness(2.4)' },
          { opacity: 1, scale: 1, filter: 'brightness(1)', duration: 0.72 },
          '-=0.04',
        )
        .fromTo('.splash-brand', { opacity: 0, y: 8 }, { opacity: 1, y: 0, duration: 0.32 }, '-=0.34')

        // Stage 3: system init lines and the pixel progress bar.
        .fromTo('.splash-msg', { opacity: 0, x: -8 }, { opacity: 1, x: 0, stagger: 0.36, duration: 0.16 }, '-=0.05')
        .to(barRef.current, { width: '100%', duration: 1.95, ease: 'steps(24)' }, '<')

        // Stage 4: enter button.
        .fromTo('.splash-enter', { opacity: 0, y: 8 }, { opacity: 1, y: 0, duration: 0.28 }, '+=0.08')
    }, root)

    return () => ctx.revert()
  }, [reduced])

  // Focus the enter button when ready.
  useEffect(() => {
    if (ready) enterRef.current?.focus({ preventScroll: true })
  }, [ready])

  // Auto-enter after "SYSTEM READY." so the intro never drags on.
  useEffect(() => {
    if (!ready) return
    const t = window.setTimeout(enter, reduced ? 900 : 1900)
    return () => window.clearTimeout(t)
  }, [ready, reduced, enter])

  // Esc skips, Enter enters once ready.
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') {
        e.preventDefault()
        enter()
      } else if (e.key === 'Enter' && ready && document.activeElement !== enterRef.current) {
        e.preventDefault()
        enter()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [enter, ready])

  return (
    <motion.div
      ref={rootRef}
      className="splash"
      data-splash="on"
      role="dialog"
      aria-modal="true"
      aria-label={`${brand.name} opening sequence`}
      exit={reduced ? { opacity: 0, transition: { duration: 0 } } : { opacity: 0, transition: { duration: 0.42, ease: 'easeIn' } }}
    >
      <div className="splash-scanlines" aria-hidden="true" />
      <div className="splash-vignette" aria-hidden="true" />
      <div className="splash-power" aria-hidden="true" />

      <button type="button" className="splash-skip" onClick={enter}>
        {intro.skip} <span aria-hidden="true">&#8250;&#8250;</span>
      </button>

      <div className="splash-inner">
        <div ref={logoRef} className="splash-logo splash-anim">
          <Logo eager className="splash-logo-img" />
        </div>

        <div className="splash-brand splash-anim">
          <p className="splash-name">{brand.name}</p>
          <p className="splash-tagline">{brand.tagline}</p>
        </div>

        <div className="splash-init" role="status" aria-live="polite">
          <ul className="splash-msgs">
            {intro.lines.map((line, i) => {
              const last = i === intro.lines.length - 1
              return (
                <li key={line} className={last ? 'splash-msg splash-msg--ready splash-anim' : 'splash-msg splash-anim'}>
                  <span aria-hidden="true">{last ? '&#9679;' : '&#9656;'}</span> {line}
                </li>
              )
            })}
          </ul>
          <div className="splash-bar" role="progressbar" aria-label="System initialization" aria-valuemin={0} aria-valuemax={100}>
            <div ref={barRef} className="splash-bar-fill" />
          </div>
        </div>

        <button
          ref={enterRef}
          type="button"
          className="splash-enter splash-anim"
          data-hidden={!ready}
          onClick={enter}
          tabIndex={ready ? 0 : -1}
        >
          <span aria-hidden="true">[</span> {intro.enter} <span aria-hidden="true">]</span>
        </button>
      </div>

      <p className="splash-foot" aria-hidden="true">
        STAR SYSTEMS / TTY-00 / {brand.creator}
      </p>
    </motion.div>
  )
}
