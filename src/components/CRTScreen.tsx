import type { ReactNode } from 'react'

/**
 * The CRT shell around the whole experience: bezel, curved glass, scanlines,
 * vignette, a slow bright band and a very light flicker. The effect layers are
 * decoration only and turn off with data-fx="off" or reduced motion.
 */
export function CRTScreen({ children, inert = false }: { children: ReactNode; inert?: boolean }) {
  return (
    <div className="crt-room" inert={inert || undefined}>
      <div className="crt-bezel">
        <div className="crt-panel">
          <div className="crt-content crt-flicker">{children}</div>
          <div className="crt-layer crt-scanlines" aria-hidden="true" />
          <div className="crt-layer crt-band" aria-hidden="true" data-motion="decor" />
          <div className="crt-layer crt-vignette" aria-hidden="true" />
        </div>
      </div>
    </div>
  )
}
