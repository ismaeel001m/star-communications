import {
  FileCheck,
  HardDrive,
  KeyRound,
  Lock,
  RefreshCw,
  ShieldCheck,
  UserCheck,
  type LucideIcon,
} from 'lucide-react'

import { PageShell } from '../components/PageShell'
import { StatusBadge } from '../components/StatusBadge'
import { securityItems } from '../data/content'

const icons: Record<string, LucideIcon> = {
  'device-auth': UserCheck,
  'room-validation': ShieldCheck,
  'key-exchange': KeyRound,
  'encrypted-comms': Lock,
  'local-storage': HardDrive,
  'replay-protection': RefreshCw,
  'file-integrity': FileCheck,
}

export function Security() {
  return (
    <PageShell metaKey="security">
      <div className="notice notice--amber" role="note">
        <span className="notice-tag">NOT YET VERIFIED</span>
        <p>
          The items below are security <b>requirements</b> for the product. None of them has been audited or verified in a public build yet, and
          this page does not claim that it has.
        </p>
      </div>

      <ul className="security-grid" aria-label="Security requirements">
        {securityItems.map((item) => {
          const Icon = icons[item.id] ?? ShieldCheck
          return (
            <li key={item.id} className="security-card">
              <div className="security-head">
                <span className="security-icon" aria-hidden="true">
                  <Icon size={19} />
                </span>
                <h2 className="security-title">{item.title}</h2>
              </div>
              <p className="security-detail">{item.detail}</p>
              <StatusBadge kind="requirement">{item.status}</StatusBadge>
            </li>
          )
        })}
      </ul>

      <section className="panel" aria-labelledby="sec-now-title">
        <h2 id="sec-now-title" className="panel-title">
          WHAT IS TRUE TODAY
        </h2>
        <ul className="tick-list">
          <li>This website is a static product site. It has no accounts and no database of messages.</li>
          <li>It does not run a message relay, process files, or ask for your location or network details.</li>
          <li>The security design is documented here as a requirement list. Verification results will be published when they exist.</li>
        </ul>
      </section>
    </PageShell>
  )
}
