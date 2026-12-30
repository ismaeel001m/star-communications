import { lazy, Suspense, useEffect } from 'react'
import { AnimatePresence, motion } from 'motion/react'
import { BrowserRouter, Route, Routes, useLocation, useNavigate } from 'react-router'

import { CRTScreen } from './components/CRTScreen'
import { SiteFooter } from './components/SiteFooter'
import { SiteHeader } from './components/SiteHeader'
import { SplashScreen } from './components/SplashScreen'
import { requestPromptFocus } from './hooks/promptFocus'
import { isTypingTarget, useReducedMotion } from './hooks/useReducedMotion'
import { StarProvider, useStar } from './hooks/useStar'
import { Home } from './sections/Home'
import { NotFound } from './sections/NotFound'

// Section pages load on demand, so the terminal home stays light.
const Features = lazy(() => import('./sections/Features').then((m) => ({ default: m.Features })))
const Network = lazy(() => import('./sections/Network').then((m) => ({ default: m.Network })))
const Security = lazy(() => import('./sections/Security').then((m) => ({ default: m.Security })))
const Download = lazy(() => import('./sections/Download').then((m) => ({ default: m.Download })))
const About = lazy(() => import('./sections/About').then((m) => ({ default: m.About })))

/** Site-wide keys: "/" focuses the command prompt, Escape returns home. */
function GlobalKeys() {
  const navigate = useNavigate()
  const { splashOpen } = useStar()

  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (splashOpen) return
      if (e.key === 'Escape') {
        const active = document.activeElement as HTMLElement | null
        if (active && ['INPUT', 'TEXTAREA', 'SELECT'].includes(active.tagName)) active.blur()
        navigate('/')
        return
      }
      if (e.key === '/' && !isTypingTarget(e)) {
        e.preventDefault()
        navigate('/')
        requestPromptFocus()
      }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [navigate, splashOpen])

  return null
}

function ScrollTop() {
  const { pathname } = useLocation()
  useEffect(() => {
    window.scrollTo(0, 0)
  }, [pathname])
  return null
}

/** Page transitions between the terminal and the section pages. */
function AnimatedRoutes() {
  const location = useLocation()
  const reduced = useReducedMotion()
  return (
    <AnimatePresence mode="wait" initial={false}>
      <motion.main
        id="main"
        key={location.pathname}
        className="site-main"
        initial={reduced ? false : { opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        exit={reduced ? undefined : { opacity: 0, y: -8 }}
        transition={{ duration: reduced ? 0 : 0.22, ease: 'easeOut' }}
      >
        <Suspense
          fallback={
            <div className="route-loading" role="status">
              LOADING MODULE <span className="route-loading-cursor" aria-hidden="true" />
            </div>
          }
        >
          <Routes location={location}>
            <Route path="/" element={<Home />} />
            <Route path="/features" element={<Features />} />
            <Route path="/network" element={<Network />} />
            <Route path="/security" element={<Security />} />
            <Route path="/download" element={<Download />} />
            <Route path="/about" element={<About />} />
            <Route path="*" element={<NotFound />} />
          </Routes>
        </Suspense>
      </motion.main>
    </AnimatePresence>
  )
}

function Shell() {
  const { splashOpen } = useStar()
  return (
    <>
      <a href="#main" className="skip-link">
        SKIP TO CONTENT
      </a>
      <CRTScreen inert={splashOpen}>
        <SiteHeader />
        <AnimatedRoutes />
        <SiteFooter />
      </CRTScreen>
      <AnimatePresence>{splashOpen && <SplashScreen key="splash" />}</AnimatePresence>
      <GlobalKeys />
    </>
  )
}

export function App() {
  return (
    <StarProvider>
      <BrowserRouter>
        <ScrollTop />
        <Shell />
      </BrowserRouter>
    </StarProvider>
  )
}
