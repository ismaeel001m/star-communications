import { Download as DownloadIcon, Globe, Laptop, Monitor, Smartphone, Terminal } from 'lucide-react'

import { PageShell } from '../components/PageShell'
import { StatusBadge } from '../components/StatusBadge'
import { platforms } from '../data/content'
import { androidBuilds } from '../data/downloads'

function platformIcon(id: string) {
  if (id === 'android' || id === 'ios') return <Smartphone size={20} aria-hidden="true" />
  if (id === 'windows') return <Monitor size={20} aria-hidden="true" />
  if (id === 'macos') return <Laptop size={20} aria-hidden="true" />
  if (id === 'linux') return <Terminal size={20} aria-hidden="true" />
  return <Globe size={20} aria-hidden="true" />
}

export function Download() {
  const builds = [...androidBuilds].sort((a, b) => a.versionCode - b.versionCode)

  return (
    <PageShell metaKey="download">
      <div className="notice notice--amber" role="note">
        <span className="notice-tag">ANDROID TEST BUILDS</span>
        <p>
          Android test builds are available below, from oldest to newest. They are debug test builds, not a store release. Install on Android
          8.0 or newer. No builds exist yet for iOS, desktop or browser.
        </p>
      </div>

      <section className="panel" aria-labelledby="builds-title">
        <h2 id="builds-title" className="panel-title">
          <DownloadIcon size={15} aria-hidden="true" /> ANDROID TEST BUILDS · OLDEST TO NEWEST
        </h2>
        <ol className="build-list">
          {builds.map((build, index) => (
            <li key={build.versionCode} className="build-card">
              <div className="build-head">
                <div>
                  <p className="build-order">
                    BUILD {String(index + 1).padStart(2, '0')} OF {String(builds.length).padStart(2, '0')} ·{' '}
                    {builds.length === 1
                      ? 'OLDEST'
                      : index === 0
                        ? 'OLDEST'
                        : index === builds.length - 1
                          ? 'NEWEST'
                          : 'NEWER'}
                  </p>
                  <h3 className="build-version">STAR COMMUNICATIONS v{build.version}</h3>
                  <p className="build-meta">
                    VERSION CODE {build.versionCode} · {build.date} · {build.size} · {build.minAndroid}
                  </p>
                </div>
                <StatusBadge kind="built">TEST BUILD</StatusBadge>
              </div>

              <ul className="build-notes">
                {build.notes.map((note) => (
                  <li key={note}>{note}</li>
                ))}
              </ul>

              <div className="build-sha">
                <span>SHA-256</span>
                <code>{build.sha256}</code>
              </div>

              <a className="btn-line build-download" href={build.url} download={`star-communications-${build.version}.apk`}>
                <DownloadIcon size={14} aria-hidden="true" /> DOWNLOAD APK v{build.version} · {build.size}
              </a>
            </li>
          ))}
        </ol>
        <p className="panel-note">
          New test builds are added at the bottom with a higher version code, so the list always reads from oldest to newest.
        </p>
      </section>

      <section className="panel" aria-labelledby="install-title">
        <h2 id="install-title" className="panel-title">
          HOW TO INSTALL A TEST BUILD
        </h2>
        <ul className="tick-list">
          <li>Download the APK on the Android phone, then open it from Downloads.</li>
          <li>Allow installs from this source if Android asks. The test build uses a debug key.</li>
          <li>Use two phones near each other. Open a room on one phone and scan its QR on the other.</li>
          <li>Allow nearby Wi-Fi or location, camera and notifications when asked.</li>
        </ul>
        <p className="panel-note">
          Test builds are not signed for the Play Store and do not get automatic updates. Install a newer build from this page to update.
        </p>
      </section>

      <ul className="platform-grid" aria-label="Platforms">
        {platforms.map((p) => (
          <li key={p.id} className="platform-card">
            <div className="platform-head">
              <span className="platform-icon" aria-hidden="true">
                {platformIcon(p.id)}
              </span>
              <div>
                <h2 className="platform-name">{p.name}</h2>
                <p className="platform-avail">{p.availability}</p>
              </div>
            </div>
            <p className="platform-note">{p.note}</p>
            <StatusBadge kind={p.kind}>{p.status}</StatusBadge>
          </li>
        ))}
      </ul>
    </PageShell>
  )
}
