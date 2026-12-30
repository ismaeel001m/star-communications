import { useState } from 'react'
import { Pause, Play } from 'lucide-react'

import { cx } from '../hooks/cx'

/**
 * Animated ASCII network diagram. This is a SIMULATION for illustration only:
 * it does not scan for Wi-Fi, detect devices, or open any connection.
 */
export function NetworkDiagram() {
  const [running, setRunning] = useState(true)

  const link = (text: string, delay: number) => (
    <span className="net-link" style={{ animationDelay: `${delay}s` }}>
      {text}
    </span>
  )

  return (
    <div className="net-card">
      <div className="net-card-head">
        <span className="net-card-title">LOCAL TOPOLOGY / SIMULATED</span>
        <button type="button" className="net-toggle" onClick={() => setRunning((v) => !v)} aria-pressed={running}>
          {running ? <Pause size={13} aria-hidden="true" /> : <Play size={13} aria-hidden="true" />}
          {running ? 'PAUSE SIMULATION' : 'RUN SIMULATION'}
        </button>
      </div>

      <div className="net-stage scroll-star" data-running={running} aria-hidden="true">
        {/* Desktop diagram */}
        <pre className="net-ascii net-ascii--wide">
          <span className="net-node">[DEVICE A]</span>
          {'\n'}
          {link('      |', 0)}
          {'\n'}
          <span className="net-net">LOCAL ROOM</span>
          {'\n'}
          {link('  /   |   \\', 0.35)}
          {'\n'}
          {link(' /    |    \\', 0.7)}
          {'\n'}
          <span className="net-node">[B]</span>
          <span className="net-gap">      </span>
          <span className="net-node">[C]</span>
          <span className="net-gap">    </span>
          <span className="net-node">[D]</span>
          {'\n'}
          {'\n'}
          <span className="net-status">
            STATUS: <b>CONNECTED</b>
          </span>
          {'\n'}
          <span className="net-status">
            MODE: <b>LOCAL</b>
          </span>
        </pre>

        {/* Mobile: same topology, tighter spacing */}
        <pre className="net-ascii net-ascii--narrow">
          <span className="net-node">[DEVICE A]</span>
          {'\n'}
          {link('     |', 0)}
          {'\n'}
          <span className="net-net">LOCAL ROOM</span>
          {'\n'}
          {link(' /  |  \\', 0.35)}
          {'\n'}
          {link(' /  |  \\', 0.7)}
          {'\n'}
          <span className="net-node">[B]</span>
          <span className="net-gap"> </span>
          <span className="net-node">[C]</span>
          <span className="net-gap"> </span>
          <span className="net-node">[D]</span>
          {'\n'}
          {'\n'}
          <span className="net-status">
            STATUS: <b>CONNECTED</b>
          </span>
          {'\n'}
          <span className="net-status">
            MODE: <b>LOCAL</b>
          </span>
        </pre>
      </div>

      <p className="sr-only">
        Simulated diagram: devices A, B, C and D share a local room and link directly over the local network. Any linked device relays frames
        to the others. No single host device is required. Status is connected. Mode is local. This is an illustration and not a real network
        scan.
      </p>

      <div className="net-legend" aria-hidden="true">
        <span className={cx('net-dot', running && 'net-dot--live')} /> SIMULATED LINK
        <span className="net-legend-sep">/</span>
        NO DEVICE DETECTION
        <span className="net-legend-sep">/</span>
        NO INTERNET REQUIRED
      </div>
    </div>
  )
}
