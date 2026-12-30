export type AndroidBuild = {
  version: string
  versionCode: number
  date: string
  size: string
  minAndroid: string
  url: string
  sha256: string
  notes: string[]
}

// Keep the list ordered from oldest to newest: the page renders in this order.
// To add a new build, add its APK under public/downloads/android/ and append
// one entry at the bottom with a higher versionCode.
export const androidBuilds: AndroidBuild[] = [
  {
    version: '0.1.0',
    versionCode: 1,
    date: '2026-12-30',
    size: '17 MB',
    minAndroid: 'Android 8.0+',
    url: '/downloads/android/star-communications-0.1.0.apk',
    sha256: '71ba398e28b6b19fd12b21b7d8145f5530300f78320b5ce7029e2ff557f0d011',
    notes: [
      'Local rooms with encrypted text messages and encrypted on-device history.',
      'Nearby device discovery and direct links on local Wi-Fi.',
      'QR room sharing: automatic hotspot join and direct link on Android 10+.',
      'Encrypted file transfer up to 5 MB; received files save to Downloads / STAR Communications.',
      'Foreground room service with a CLOSE ROOM notification action.',
      'Debug test build. Not a store release. It does not update itself.',
    ],
  },
  {
    version: '0.1.1',
    versionCode: 2,
    date: '2026-12-30',
    size: '13 MB',
    minAndroid: 'Android 8.0+',
    url: '/downloads/android/star-communications-0.1.1.apk',
    sha256: '8b88148b41865d261b43cbb3d2b92f1e63b0be930b12c25a27c38b5ea8463122',
    notes: [
      'Swiping the app away now closes the room, stops the service and stops the host hotspot.',
      'Only one file sends at a time. The FILE button is disabled while sending, and the receiver keeps one incoming file at a time.',
      'Includes all v0.1.0 features: local rooms, encrypted messages and history, discovery, QR hotspot sharing, 5 MB encrypted files and the CLOSE ROOM notification action.',
      'Debug test build. Not a store release. It does not update itself.',
    ],
  },
  {
    version: '0.1.2',
    versionCode: 3,
    date: '2026-12-30',
    size: '13 MB',
    minAndroid: 'Android 8.0+',
    url: '/downloads/android/star-communications-0.1.2.apk',
    sha256: '25a81a3ff5508d5141a143a5f2ff87f55dafead0fb855807e41310a5f1eb0353',
    notes: [
      'Adds an in-app update check. At app start, the app reads the small version file on the site over HTTPS and shows a banner with an OPEN DOWNLOAD PAGE link when a newer test build exists.',
      'Includes all v0.1.1 fixes: swipe away closes the room, service and hotspot, and only one file transfers at a time.',
      'Debug test build. Not a store release. It does not install updates by itself.',
    ],
  },
]
