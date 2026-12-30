import { Info, Radio, WifiOff } from 'lucide-react'

import { NetworkDiagram } from '../components/NetworkDiagram'
import { PageShell } from '../components/PageShell'

const steps = [
  { n: '01', title: 'A ROOM OPENS', text: 'One device starts a room on the local Wi-Fi network. Other devices can join with the room key or by scanning a QR code.' },
  { n: '02', title: 'DEVICES LINK DIRECTLY', text: 'Nearby devices find each other and open direct links. A QR code can also share the sharing phone hotspot and direct port.' },
  { n: '03', title: 'DATA MOVES LOCALLY', text: 'Messages and encrypted file chunks travel between linked devices. Linked devices relay frames. No central relay or host device is required.' },
]

export function Network() {
  return (
    <PageShell metaKey="network">
      <div className="notice notice--amber" role="note">
        <span className="notice-tag">SIMULATION ONLY</span>
        <p>
          The diagram on this page is an animation for illustration. This website does <b>not</b> scan for Wi-Fi, detect nearby devices, or open
          any network connection.
        </p>
      </div>

      <div className="network-grid">
        <NetworkDiagram />

        <div className="network-side">
          <section className="panel" aria-labelledby="how-title">
            <h2 id="how-title" className="panel-title">
              HOW A ROOM WORKS
            </h2>
            <ol className="step-list">
              {steps.map((s) => (
                <li key={s.n} className="step">
                  <span className="step-n">{s.n}</span>
                  <div>
                    <h3 className="step-title">{s.title}</h3>
                    <p className="step-text">{s.text}</p>
                  </div>
                </li>
              ))}
            </ol>
          </section>

          <section className="panel" aria-labelledby="net-status-title">
            <h2 id="net-status-title" className="panel-title">
              LINK STATUS / SIMULATED
            </h2>
            <dl className="stat-list">
              <div className="stat">
                <dt>STATUS</dt>
                <dd>
                  <span className="live-dot" aria-hidden="true" /> CONNECTED
                </dd>
              </div>
              <div className="stat">
                <dt>MODE</dt>
                <dd>LOCAL</dd>
              </div>
              <div className="stat">
                <dt>TRANSPORT</dt>
                <dd>
                  <Radio size={13} aria-hidden="true" /> LOCAL WI-FI / QR HOTSPOT / BLUETOOTH (PLANNED)
                </dd>
              </div>
              <div className="stat">
                <dt>INTERNET</dt>
                <dd>
                  <WifiOff size={13} aria-hidden="true" /> NOT REQUIRED
                </dd>
              </div>
            </dl>
          </section>
        </div>
      </div>

      <section className="panel" aria-labelledby="not-do-title">
        <h2 id="not-do-title" className="panel-title">
          <Info size={15} aria-hidden="true" /> WHAT THIS PAGE DOES NOT DO
        </h2>
        <ul className="tick-list">
          <li>It does not scan your Wi-Fi network.</li>
          <li>It does not detect or list nearby devices.</li>
          <li>It does not send, receive, or store any messages or files.</li>
        </ul>
        <p className="panel-note">
          On this website, device discovery, room links and file transfer are not available. The internal Android build has local rooms,
          messaging, discovery and encrypted file sharing up to 5 MB. Bluetooth is still planned.
        </p>
      </section>
    </PageShell>
  )
}
