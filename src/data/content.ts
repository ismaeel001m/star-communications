// All site copy lives here so sections and components only lay it out.
// Status labels are honest: BUILT · INTERNAL means an internal Android build
// has it, not a public release. PLANNED items are not built yet.

export const brand = {
  name: 'STAR COMMUNICATIONS',
  shortName: 'STAR',
  creator: 'ISMAEEL M',
  tagline: 'CONNECT LOCALLY. COMMUNICATE FREELY.',
  version: '0.1.0',
  logo: '/images/star-communications-logo.webp',
  systemStatus: 'READY',
  networkMode: 'LOCAL-FIRST',
  privacy: 'PRIORITY',
}

export const intro = {
  lines: [
    'INITIALIZING STAR SYSTEM...',
    'LOADING COMMUNICATION MODULE...',
    'CHECKING LOCAL NETWORK INTERFACE...',
    'INITIALIZING TERMINAL...',
    'SYSTEM READY.',
  ],
  enter: 'ENTER SYSTEM',
  skip: 'SKIP INTRO',
}

export const bootLines = [
  'STAR COMMUNICATIONS',
  '------------------------------',
  '',
  'SYSTEM STATUS: READY',
  'NETWORK MODE: LOCAL-FIRST',
  'PRIVACY: PRIORITY',
  '',
  'CONNECT LOCALLY.',
  'COMMUNICATE FREELY.',
  '',
  "TYPE 'HELP' TO EXPLORE.",
]

export const terminalIntro = {
  prompt: 'STAR://HOME >',
  placeholder: "TYPE A COMMAND, OR PRESS TAB TO COMPLETE",
  hint: 'HELP · ARROWS: FEATURES · ENTER: OPEN · ESC: HOME · /: FOCUS',
}

export type StatusKind = 'built' | 'planned' | 'limit' | 'requirement' | 'design'

export type FeaturePoint = {
  name: string
  status: string
  kind: StatusKind
  detail: string
}

export type FeatureId = 'messaging' | 'files' | 'connection' | 'platforms' | 'privacy'

export type Feature = {
  id: FeatureId
  num: string
  label: string
  short: string
  kicker: string
  command: string
  summary: string
  description: string[]
  ascii: string
  points: FeaturePoint[]
}

export const features: Feature[] = [
  {
    id: 'messaging',
    num: '01',
    label: 'OFFLINE MESSAGING',
    short: 'MESSAGING',
    kicker: 'LOCAL MESSAGING / PRIVATE ROOMS / LOCAL HISTORY',
    command: 'features messaging',
    summary: 'Talk to nearby devices. No internet. No central server.',
    description: [
      'STAR COMMUNICATIONS sends messages directly between devices on a local network. The internal Android build has local rooms, encrypted text messages and encrypted history saved on each device.',
      'Devices link directly and relay frames to each other. Messages stay on the device, and no central message relay is used. A group can keep talking when the internet is down.',
    ],
    ascii: [
      ' .---------------------.',
      ' |  .---------------.  |',
      ' |  | > HELLO THERE |  |',
      " |  '---------------'  |",
      ' |         .-.         |',
      " |   .-----' '-----.   |",
      ' |   |  .---------. |  |',
      ' |   |  | HI BACK | |  |',
      " |   |  '---------' |  |",
      " |   '--------------'  |",
      " '---------------------'",
      '   DEVICE A <-> DEVICE B',
    ].join('\n'),
    points: [
      { name: 'LOCAL MESSAGING', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: encrypted text messages between linked devices.' },
      { name: 'PRIVATE ROOMS', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: open a room with a room key or scan a QR code to join.' },
      { name: 'MESSAGE HISTORY', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: conversation history is saved on each device and encrypted at rest.' },
    ],
  },
  {
    id: 'files',
    num: '02',
    label: 'SECURE FILE SHARING',
    short: 'FILE SHARING',
    kicker: 'DIRECT TRANSFER / ENCRYPTED CHUNKS / 5 MB LIMIT',
    command: 'features files',
    summary: 'Send a file device to device in encrypted chunks.',
    description: [
      'File sharing moves data directly between linked devices in the same room. The internal Android build sends files in encrypted, signed chunks, up to 5 MB per file. A 50 MB limit is a future target, not a current feature.',
      'Each chunk is checked for integrity when it arrives. Live progress, a separate whole-file hash view, resume and retry are planned for later.',
    ],
    ascii: [
      '      .-------------.',
      '      | archive.bin |',
      '      |  ##########  |',
      '      |  ##########  |',
      "      '------+------'",
      '             |',
      '      [#########.....] 64%',
      '             |',
      '      .------+------.',
      '      |   RECEIVER  |',
      "      '-------------'",
      '    LIMIT: 5 MB / BUILT INTERNAL',
    ].join('\n'),
    points: [
      { name: 'ENCRYPTED FILE SHARING', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: files are split into encrypted, signed chunks and sent to linked devices.' },
      { name: 'MAXIMUM FILE SIZE', status: 'CURRENT LIMIT: 5 MB', kind: 'limit', detail: 'The Android internal build allows 5 MB per file. A 50 MB limit is a future target.' },
      { name: 'TRANSFER PROGRESS', status: 'PLANNED', kind: 'planned', detail: 'Show live progress for each transfer.' },
      { name: 'FILE INTEGRITY', status: 'PLANNED', kind: 'planned', detail: 'Each encrypted chunk is authenticated. A separate whole-file hash view is planned.' },
      { name: 'RESUME AND RETRY', status: 'PLANNED', kind: 'planned', detail: 'Resume an interrupted transfer or retry a failed one where supported.' },
    ],
  },
  {
    id: 'connection',
    num: '03',
    label: 'LOCAL DEVICE CONNECTION',
    short: 'LOCAL CONNECTION',
    kicker: 'LOCAL WI-FI / DEVICE DISCOVERY / QR SHARING',
    command: 'features connection',
    summary: 'Nearby devices find each other and link directly over local Wi-Fi.',
    description: [
      'A room runs on local Wi-Fi. Devices announce themselves, link directly and relay frames to each other. The room does not depend on one host device or a cloud service.',
      'The internal Android build has device discovery, direct links and QR room sharing. One phone can show a QR code that starts a private hotspot and gives its direct port, so a second phone joins without manual hotspot setup. Bluetooth is planned through supported native APIs.',
    ],
    ascii: [
      '   [ DEVICE A ]     [ DEVICE B ]',
      '         \\               /',
      '          \\             /',
      '          [ LOCAL ROOM ]',
      '          /             \\',
      '   [ DEVICE C ]     [ DEVICE D ]',
      '  DIRECT LINKS + RELAY / ANDROID',
    ].join('\n'),
    points: [
      { name: 'LOCAL WI-FI NETWORKING', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: uses local Wi-Fi and needs no internet connection.' },
      { name: 'DEVICE DISCOVERY', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android internal build: finds nearby devices with local broadcast and opens direct links.' },
      { name: 'LOCAL ROOM LINKS', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Devices link directly and relay frames. No single host device is required to keep the room running.' },
      { name: 'QR ROOM SHARING', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Android 10+ starts a private hotspot and shares the room key, direct port and hotspot details in a QR code.' },
      { name: 'BLUETOOTH', status: 'PLANNED', kind: 'planned', detail: 'Through supported native platform APIs only.' },
    ],
  },
  {
    id: 'platforms',
    num: '04',
    label: 'CROSS-PLATFORM',
    short: 'CROSS-PLATFORM',
    kicker: 'ANDROID / iOS / WINDOWS / macOS / LINUX / BROWSER',
    command: 'features platforms',
    summary: 'One room. Many kinds of devices.',
    description: [
      'STAR COMMUNICATIONS is planned as a native application for Android, iOS, Windows, macOS and Linux. An internal Android build exists for local rooms, encrypted messaging, discovery, QR room sharing and 5 MB encrypted file sharing. iOS and desktop clients are planned.',
      'Browser access is planned with limitations. A web page cannot discover local devices or open Bluetooth the way a native app can.',
    ],
    ascii: [
      '  .------.  .------.  .------.',
      '  |  A   |  |  i   |  |  W   |',
      "  '------'  '------'  '------'",
      '  ANDROID     iOS     WINDOWS',
      '  .------.  .------.  .------.',
      '  |  M   |  |  L   |  |  B   |',
      "  '------'  '------'  '------'",
      '   macOS      LINUX    BROWSER',
      '    ONE ROOM. MANY DEVICES.',
    ].join('\n'),
    points: [
      { name: 'ANDROID', status: 'BUILT · INTERNAL', kind: 'built', detail: 'Internal build: rooms, messaging, discovery, QR sharing and 5 MB encrypted file sharing. No public release yet.' },
      { name: 'iOS', status: 'PLANNED', kind: 'planned', detail: 'Native build with platform network limits.' },
      { name: 'WINDOWS / macOS / LINUX', status: 'PLANNED', kind: 'planned', detail: 'Desktop clients for opening and joining local rooms.' },
      { name: 'BROWSER', status: 'PLANNED — LIMITED', kind: 'limit', detail: 'Reduced access. No device discovery or Bluetooth.' },
    ],
  },
  {
    id: 'privacy',
    num: '05',
    label: 'PRIVACY FIRST',
    short: 'PRIVACY',
    kicker: 'LOCAL-FIRST / NO RELAY / ENCRYPTION REQUIREMENT',
    command: 'features privacy',
    summary: 'Your messages stay with your devices.',
    description: [
      'The architecture is local-first. Data is stored on the device by default. There is no central message relay in the design.',
      'Authenticated device connections and end-to-end encryption are implementation requirements. They are not claimed as finished on this site.',
    ],
    ascii: [
      '        .-----------.',
      '        |   .---.   |',
      '        |   | K |   |',
      "        |   '---'   |",
      '        |  [#####]  |',
      "        '-----+-----'",
      '             / \\',
      '      NO CENTRAL RELAY',
      '     STORAGE ON DEVICE',
      '    E2EE: REQUIREMENT',
    ].join('\n'),
    points: [
      { name: 'LOCAL-FIRST ARCHITECTURE', status: 'DESIGN GOAL', kind: 'design', detail: 'Devices talk directly on the local network.' },
      { name: 'NO CENTRAL MESSAGE RELAY', status: 'DESIGN RULE', kind: 'design', detail: 'Messages do not pass through a STAR server.' },
      { name: 'LOCAL STORAGE BY DEFAULT', status: 'DESIGN GOAL', kind: 'design', detail: 'History stays on the device unless the user exports it.' },
      { name: 'AUTHENTICATED DEVICE CONNECTIONS', status: 'REQUIREMENT', kind: 'requirement', detail: 'A device proves its identity before it joins a room.' },
      { name: 'END-TO-END ENCRYPTION', status: 'IMPLEMENTATION REQUIREMENT', kind: 'requirement', detail: 'Messages and files are encrypted between devices.' },
    ],
  },
]

export const featureIds = features.map((f) => f.id)

export type Platform = {
  id: string
  name: string
  availability: string
  status: string
  kind: StatusKind
  note: string
}

export const platforms: Platform[] = [
  { id: 'android', name: 'ANDROID', availability: 'TEST BUILDS AVAILABLE', status: 'BUILT · TEST BUILDS', kind: 'built', note: 'Android test builds are available on this site, from oldest to newest. Local rooms, encrypted messaging, device discovery, QR room sharing and 5 MB encrypted file sharing. Test builds are debug-signed, not a store release.' },
  { id: 'ios', name: 'iOS', availability: 'NO PUBLIC BUILD YET', status: 'PLANNED', kind: 'planned', note: 'Planned native app. Bluetooth through supported iOS APIs only.' },
  { id: 'windows', name: 'WINDOWS', availability: 'NO PUBLIC BUILD YET', status: 'PLANNED', kind: 'planned', note: 'Planned desktop client for opening and joining local rooms on local Wi-Fi.' },
  { id: 'macos', name: 'macOS', availability: 'NO PUBLIC BUILD YET', status: 'PLANNED', kind: 'planned', note: 'Planned desktop client for Apple laptops and desktops.' },
  { id: 'linux', name: 'LINUX', availability: 'NO PUBLIC BUILD YET', status: 'PLANNED', kind: 'planned', note: 'Planned desktop client for Linux distributions.' },
  { id: 'browser', name: 'BROWSER', availability: 'NO PUBLIC BUILD YET', status: 'PLANNED — LIMITED', kind: 'limit', note: 'Planned browser access with reduced features. No device discovery or Bluetooth.' },
]

export type SecurityItem = {
  id: string
  title: string
  status: string
  detail: string
}

export const securityItems: SecurityItem[] = [
  { id: 'device-auth', title: 'DEVICE AUTHENTICATION', status: 'DESIGN REQUIREMENT', detail: 'Each device proves its identity before it can join a room.' },
  { id: 'room-validation', title: 'ROOM VALIDATION', status: 'DESIGN REQUIREMENT', detail: 'Every room checks the joining device and its access to that room.' },
  { id: 'key-exchange', title: 'SECURE KEY EXCHANGE', status: 'DESIGN REQUIREMENT', detail: 'Session keys are agreed between the devices, not fetched from a server.' },
  { id: 'encrypted-comms', title: 'ENCRYPTED COMMUNICATION', status: 'IMPLEMENTATION REQUIREMENT', detail: 'Messages and files are encrypted end to end between the devices in a room.' },
  { id: 'local-storage', title: 'LOCAL STORAGE', status: 'DESIGN REQUIREMENT', detail: 'Messages and files are stored on the device by default.' },
  { id: 'replay-protection', title: 'REPLAY PROTECTION', status: 'DESIGN REQUIREMENT', detail: 'Old handshake frames and old messages are rejected.' },
  { id: 'file-integrity', title: 'FILE INTEGRITY VERIFICATION', status: 'DESIGN REQUIREMENT', detail: 'The receiver checks each file against a hash before accepting it.' },
]

export const roadmap: { phase: string; title: string; detail: string; status: string; kind: StatusKind }[] = [
  { phase: '01', title: 'PROTOCOL DESIGN', detail: 'Room model, signed handshake, encrypted message and file chunk frames are in use in the internal Android build.', status: 'BUILT · INTERNAL', kind: 'built' },
  { phase: '02', title: 'LOCAL MESSAGING CORE', detail: 'Android internal build has local rooms, encrypted messaging, discovery, encrypted history and a background room service.', status: 'BUILT · INTERNAL', kind: 'built' },
  { phase: '03', title: 'LOCAL FILE TRANSFER', detail: 'Android internal build sends encrypted files up to 5 MB. A 50 MB limit, live progress, whole-file hash view, resume and retry are future work.', status: 'BUILT · 5 MB LIMIT', kind: 'built' },
  { phase: '04', title: 'NATIVE CLIENTS', detail: 'Android internal build exists. Desktop platforms are next, then iOS.', status: 'PARTIAL · INTERNAL', kind: 'built' },
  { phase: '05', title: 'SECURITY REVIEW', detail: 'Verify every security requirement and publish the results.', status: 'PLANNED', kind: 'planned' },
  { phase: '06', title: 'PUBLIC RELEASE', detail: 'Publish signed builds and real download links on this site.', status: 'PLANNED', kind: 'planned' },
]

export const siteTech = ['REACT', 'TYPESCRIPT', 'VITE', 'TAILWIND CSS', 'GSAP', 'FRAMER MOTION', 'LUCIDE REACT', 'VT323', 'IBM PLEX MONO']

export const productTech = ['ANDROID', 'iOS', 'WINDOWS', 'macOS', 'LINUX', 'BROWSER', 'LOCAL WI-FI', 'BLUETOOTH (NATIVE APIs)']

export const aboutCopy = {
  vision: 'A world where nearby devices can talk without the internet, a server, or a subscription.',
  mission: 'Build a local-first messenger that is private by design, easy to use, and honest about what it can do.',
  offlineFirst: [
    'The network is optional. Two devices on the same local network should be able to talk even when the internet is down.',
    'A room runs between nearby devices, not on a company server. Linked devices relay frames to each other, so no single host device is required to keep the room running.',
  ],
  privacyFirst: [
    'Data stays on the device by default. There is no central message relay in the design.',
    'Encryption and device authentication are requirements, not optional extras. This site will not call them finished until they are built and verified.',
  ],
}

export const sectionMeta: Record<string, { route: string; kicker: string; title: string; lead: string }> = {
  features: {
    route: 'STAR://FEATURES',
    kicker: 'SYSTEM MODULES / 05',
    title: 'FEATURES',
    lead: 'Five modules form STAR COMMUNICATIONS. Each point shows its real status: built internal, planned, requirement or design goal.',
  },
  network: {
    route: 'STAR://NETWORK',
    kicker: 'LOCAL TOPOLOGY / SIMULATION',
    title: 'NETWORK',
    lead: 'Nearby devices find each other, link directly and relay frames. Nothing touches the internet.',
  },
  security: {
    route: 'STAR://SECURITY',
    kicker: 'TRUST MODEL / REQUIREMENTS',
    title: 'SECURITY',
    lead: 'These are the security requirements for the product. They are not yet verified, and this site does not claim otherwise.',
  },
  download: {
    route: 'STAR://DOWNLOAD',
    kicker: 'BUILD CHANNELS / 06',
    title: 'DOWNLOAD',
    lead: 'Android test builds are available below, from oldest to newest. Other platforms are still planned.',
  },
  about: {
    route: 'STAR://ABOUT',
    kicker: 'SYSTEM LOG / CREATOR',
    title: 'ABOUT',
    lead: 'A local-first communication system designed and built by ISMAEEL M.',
  },
}
