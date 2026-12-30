# STAR COMMUNICATIONS — Android app (v0.1.2)

**CONNECT LOCALLY. COMMUNICATE FREELY.**  
Created by ISMAEEL M.

This is a separate Android project for the STAR COMMUNICATIONS app. It does
not change the website. The first build contains two working parts:

1. **Offline messaging room** — a local chat room with history saved in a
   private SQLite database on the device. Messages work with no internet,
   account or server. Messages sent while the room is closed stay on the
   device. Room messages are encrypted end to end with a key derived from the
   room key. Saved message text and sender display names are also encrypted in
   the database.
2. **Local device connection** — devices on the same Wi-Fi network or phone
   hotspot find each other over UDP broadcast and open direct TCP links. Text
   messages go to every open link and relay once through linked devices.
3. **Room QR sharing** — tap **SHOW QR** on one phone and **SCAN QR** on a
   second phone. On Android 10 and newer, the first phone starts a private
   hotspot and the QR code carries the room key, hotspot name and password,
   and the host port. The second phone reads the QR, joins the hotspot, and
   opens the same room with a direct link. No manual hotspot setup is needed.
4. **File transfer** — in an open room, tap **FILE**, pick a file (up to
   5 MB), and it is encrypted, sent in chunks to every linked device, and
   saved under **Downloads / STAR Communications** on Android 10+ (app
   storage on Android 8-9).
5. **Update check** — when the app starts, it reads the small version file
   at `https://star-communications.vercel.app/downloads/android/latest.json`
   over HTTPS. If the file has a newer version code, the app shows a banner
   with an **OPEN DOWNLOAD PAGE** button. The check sends no device data and
   does not download or install an APK. Messages and files stay on the local
   Wi-Fi or hotspot.

The UI uses the official orange pixel logo, Silkscreen and IBM Plex Mono, with
an orange CRT look. The app opens on a native launch screen with the official
logo on a black background, for Android 11 and older and for Android 12+.

## Build and run

Open the `android-app` folder in Android Studio, or use Gradle from a terminal:

```sh
cd android-app
./gradlew assembleDebug          # APK at app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM tests for protocol, crypto and loopback links
./gradlew installDebug           # install on a connected device or emulator
```

On Windows Git Bash, `./gradlew` works. From `cmd.exe`, use `gradlew.bat`.

This project uses AGP 9.5.3, Gradle 9.6.0, Kotlin 2.5.0 (Compose compiler
plugin), compileSdk/targetSdk 37, minSdk 26, and JDK 17+.

`local.properties` is machine-local and ignored by git. Set `sdk.dir` to your
Android SDK path if Android Studio does not create it.

## Try the room with two devices

1. Both phones only need to be near each other. On Android 10+, scanning the
   host's QR joins its private hotspot automatically. On Android 8-9, connect
   both phones to the same Wi-Fi network or hotspot yourself.
2. Install and open STAR on both phones. If Android 17 or newer asks for
   **Nearby devices** access (the `ACCESS_LOCAL_NETWORK` permission), allow it.
   The room needs this permission to open local sockets. On Android 13 or newer,
   the app also asks to show notifications so the open room has a status
   notification. On Android 16 and older, no nearby devices prompt appears.
3. On the first phone, keep or change the **ROOM KEY** (default `STARLOCAL`),
   then tap **OPEN ROOM**. To share the key, tap **SHOW QR**.
4. On the second phone, tap **SCAN QR** and scan the first phone's code. Allow
   camera access if asked. On Android 10+, allow nearby Wi-Fi/location if
   asked and accept the system Wi-Fi prompt: the phone joins the host's
   hotspot and links to the host by itself. Allow **Nearby devices** access on
   Android 17+ if asked. On Android 8-9, the room key fills in and the room
   opens on the same Wi-Fi. You can also type the same room key and tap
   **OPEN ROOM** on both phones.
5. Wait for the other phone to appear under **LOCAL DEVICES** as `LINKED`. Then
   type and tap **SEND**, or tap **FILE** to send a file up to 5 MB. Both room
   logs show the message or file. The host hotspot stays on while the room and
   QR are open, and stops when the room closes.

While a room is open, a status notification says `STAR ROOM OPEN`. The room
keeps running when you switch to another app, lock the phone, or Android
destroys the app screen in the background. The foreground service owns the
open room, so the screen reads the room state from the service again when you
return. Close the room in the app or with the notification's **CLOSE ROOM**
action to stop it. Swiping the app away also stops the room.

The Android 10+ QR code shares the room key, host id, host port, and the
private hotspot name and password. The hotspot has no internet. On Android
8-9 the QR code shares only the room key, so both phones must use the same
Wi-Fi network or hotspot. On a phone that already has another room open,
scanning a QR code switches to the scanned room.

With no second device, the room still works as a local notepad-style chat:
messages are saved on this device. To clear them, tap **CLEAR LOCAL**.

## How local discovery, links and message encryption work

- **Device identity:** each device makes an ECDSA P-256 key pair on first
  launch. The device id is a fingerprint of the public key. Each device signs
  its `HELLO`, `WELCOME` and `MSG` frames, and the receiver checks the
  signature and the id-to-key binding. Another device cannot claim the same id
  without its private key. The first public key seen for an id is pinned for
  the session.
- **Identity codes:** each device shows an `IDENTITY CODE` (`XXXX-XXXX-XXXX`)
  made from its public key. Compare codes face to face and mark the peer
  `VERIFIED`. Verified ids are saved per room. Unverified peers show `UNVERIFIED`.
  Two peers with the same display name show `NAME CONFLICT`.
- **Discovery:** every open room broadcasts a `STAR/3|HELLO` frame over UDP
  port `45891` every 2 seconds. The frame carries a device id, device name,
  room tag (first 16 hex chars of a SHA-256 of the room key), TCP port, public
  key and signature. This frame is not encrypted.
- **TCP port:** the first free port in `45892..45910`, or a free ephemeral
  port if all of those are busy.
- **Linking:** a discovered device with the lower device id opens a TCP
  connection and sends a signed `HELLO`. The other device checks the room tag
  and signature and answers a signed `WELCOME`. Devices with a different room
  key or a bad signature are rejected. The handshake is not encrypted.
- **Message encryption:** before sending, the app derives a 256-bit AES key
  from the room key with PBKDF2-HMAC-SHA256 (100,000 iterations, with the room
  tag as salt). Each message gets a fresh 96-bit random nonce and is sealed
  with AES-256-GCM (128-bit tag). The encrypted payload holds the sender
  display name and message text. Additional authenticated data binds the
  message id, sender device id, room tag and timestamp, so changes to them
  make decryption fail and the frame is dropped.
- **Local history encryption:** before a message is saved, the app encrypts
  the sender display name and message text with AES-256-GCM. The 256-bit key
  is held in Android Keystore (hardware-backed when the device supports it)
  and does not leave it. Each value gets a fresh random nonce, and
  authenticated data binds it to the message id, room tag, sender device id
  and timestamp. Rows saved by database version 1 are encrypted on first open
  of database version 2.
- **Messages:** newline-delimited `STAR/3|MSG` frames carry a message id,
  sender device id, room tag, timestamp, nonce, ciphertext, public key and
  signature. Every field is
  UTF-8, Base64url encoded so newlines and `|` are safe. Linked devices relay
  the ciphertext frame without changing it. Max frame is 16 KiB, max message
  is 2000 characters.
- **Files:** files are split into 4096-byte chunks. Each chunk is sealed with
  AES-256-GCM under the room key with a fresh nonce, and the authenticated
  data binds it to the file id, chunk index, sender id, room tag and
  timestamp. Each chunk is a signed `STAR/3|FILE` frame, relayed like a
  message. The receiver rebuilds the file in memory and saves it only when
  every chunk is present and checks out. Max file is 5 MB (1280 chunks).
- **Heartbeats:** `PING` every 5 seconds, `PONG` reply, 15 second socket idle
  timeout. Peers that stop announcing disappear after 8 seconds.
- **Relay and duplicates:** a message id is processed once per device and
  relayed to other open links. Message ids stop relay loops.
- **Background room:** while a room is open, `RoomService` runs as a
  foreground service with a `specialUse` type and an ongoing notification.
  The service owns `RoomSession` (links, discovery, QR hotspot, file transfers
  and history). The activity ViewModel only binds to the service and forwards
  actions, so destroying the screen in the background does not stop the room.
  The service holds a CPU wake lock and a Wi-Fi lock so discovery, links and
  heartbeats keep working when the app is in the background or the screen is
  locked. The notification has a **CLOSE ROOM** action that closes the room
  and stops the service.
- **Permissions:** `INTERNET`, `ACCESS_NETWORK_STATE`, `ACCESS_WIFI_STATE`,
  `CHANGE_WIFI_STATE`, `CHANGE_NETWORK_STATE`, `CHANGE_WIFI_MULTICAST_STATE`,
  `ACCESS_LOCAL_NETWORK` (runtime permission on Android 17+),
  `NEARBY_WIFI_DEVICES` (runtime permission on Android 13+, only for QR
  hotspot sharing), `ACCESS_FINE_LOCATION` (Android 10-12 only, for QR hotspot
  sharing), `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE`,
  `POST_NOTIFICATIONS` (runtime permission on Android 13+), `WAKE_LOCK`, and
  `CAMERA` (runtime permission, only to scan a room QR code). No contacts or
  storage permission.

## Limits

These limits are real and shown in the app too:

- **Encryption scope.** Room message content (sender display name, text) and
  file chunk bytes are encrypted end to end. Device ids, device names in
  discovery and the link handshake, room tags, message ids, timestamps,
  message and file sizes, file names and MIME types in the frame header,
  heartbeats and the discovery and link handshake stay plain text on the local
  network.
- **Shared room key, weak keys.** The room key is the encryption secret for
  every device in the room. A short or common room key can be guessed offline
  from captured traffic. Use a long, random room key. There is no forward
  secrecy: if the room key leaks later, captured messages can be decrypted.
- **Identity check is manual.** Devices sign frames and pin public keys, but
  the app does not know who owns a code until users compare `IDENTITY CODE`
  values face to face and mark the peer `VERIFIED`. An unverified peer can still
  read messages if it knows the room key. Every linked device can decrypt
  messages.
- **Software key storage.** The private key is stored in app-private
  SharedPreferences, not in hardware-backed keystore. Root access or a full
  device compromise can read it. No key rotation yet.
- **Local history protection.** Message text and sender display names are
  encrypted in the SQLite database with a device-local AES-256-GCM key in
  Android Keystore. Room tag, message id, sender device id, timestamp and
  link flags stay plain text in the database so rows can be listed and
  cleared. The key is usable while the app runs on the device; a copied
  database file cannot be read without that device key, but root access or a
  full device compromise can still read history. A row that fails its
  integrity check is left out of the list.
- **No history sync.** A newly linked device receives only new messages from
  that point on. Old messages stay on the device that saved them.
- **Files.** One file at a time in each direction, up to 5 MB, sent to all
  linked devices. The **FILE** button is disabled while a file is sending, and
  the receiver keeps only one incomplete incoming file at a time. The whole
  file is held in memory while sending or receiving. Files are saved to
  **Downloads / STAR Communications** on Android 10+; on Android 8-9 they are
  saved in the app's own files, not the public Downloads folder. There is no
  file picker preview and no cross-platform support. No accounts, cloud, or
  internet fallback. The only internet request is the version-file check at
  app start; messages and files never use the internet.
- **Hotspot sharing.** Automatic hotspot join needs Android 10+; Android 8-9
  needs both phones on the same Wi-Fi or a manually shared hotspot. Android
  shows its own confirmation prompt when joining the host hotspot. The host
  hotspot stops when the room closes or the app is swiped away.
- **Background use.** While a room is open, a foreground service and status
  notification keep it running when you switch apps, lock the phone, or Android
  destroys the screen in the background. The room is not restored if the whole
  app process is killed by the system or the user. Closing the room, tapping
  **CLOSE ROOM** in the notification, or swiping the app away stops the service
  and the room. The service holds a CPU wake lock and a Wi-Fi lock, so battery
  use is higher while a room is open. On Android 13+, allow notifications to
  see the ongoing status; if you deny it, the service still runs.
- **Network requirements.** Client isolation on public Wi-Fi, VPN-only
  networks, and some guest networks block device-to-device traffic.
- **Simulator note.** One emulator works as a single local device. Testing two
  emulators on one host needs port forwarding or separate network namespaces.
  Real phones on one hotspot are the intended test.

## Tests

`./gradlew testDebugUnitTest` runs JVM tests that do not need a phone:

- `RoomProtocolTest`: room key normalization and tags, frame round trips,
  malformed frame rejection.
- `RoomQrTest`: v1 and v2 QR payload round trips (host, port, hotspot), room
  key normalization, rejection of non-STAR or invalid QR text.
- `MessageCipherTest`: key derivation, encrypt/decrypt round trip, wrong-key
  and tamper rejection, fresh nonces.
- `FileCipherTest`: file chunk encrypt/decrypt round trip, wrong-key,
  metadata and tamper rejection, size limits.
- `HistoryCipherTest`: local history encrypt/decrypt round trip, plaintext
  hiding, fresh nonces, wrong-key, tamper and metadata rejection.
- `LocalRoomManagerTest`: real loopback sockets for linking two devices,
  rejecting a different room key, QR host/port direct join without discovery,
  message exchange, encrypted bytes on the wire, message and file relay
  through a middle device, duplicate suppression, and chunked file transfer.

## Project layout

```text
app/src/main/java/com/starcommunications/app/
  MainActivity.kt            Compose host, local-network and notification permissions
  StarViewModel.kt           binds to RoomService and forwards screen actions
  RoomService.kt             owns the open room, foreground notification and locks
  RoomSession.kt             room state, history, links, QR hotspot, file transfers
  protocol/RoomProtocol.kt   STAR/3 frames, encoding, room rules and tags
  protocol/DeviceIdentity.kt per-device signing key, device id, verify code
  protocol/RoomQr.kt         room QR payload (v1/v2) encode and parse
  protocol/MessageCipher.kt  AES-256-GCM message encryption and key derivation
  protocol/FileCipher.kt     AES-256-GCM file chunk encryption
  network/LocalRoomManager.kt  UDP discovery, TCP links, relay, file chunks
  network/LocalHotspot.kt    private phone hotspot for QR sharing
  network/HotspotConnector.kt  joins a QR hotspot automatically
  data/FileSaver.kt          saves received files to Downloads
  data/MessageStore.kt       encrypted SQLite history (schema v2)
  data/HistoryCipher.kt      AES-256-GCM for saved messages and sender names
  data/HistoryKeyStore.kt    Android Keystore key for local history
  data/RoomPreferences.kt    device identity, verified peers, name, last room key
  model/Models.kt            chat, peer and room state
  ui/StarScreen.kt           room setup, device list, QR code, log, composer
  ui/theme/StarTheme.kt      orange CRT colors and pixel type
app/src/test/...             JVM tests
app/src/main/res/font/       Silkscreen and IBM Plex Mono (OFL, see licenses/)
app/src/main/res/drawable/launch_screen.xml   native launch screen (Android 11 and older)
app/src/main/res/values-v31/themes.xml        Android 12+ splash screen theme
app/src/main/res/drawable-nodpi/             official logo and splash emblem
```

The Android launch screen uses the official logo for the starting window on
Android 11 and older, and the Android 12+ splash screen API. Both use the same
black background as the app so the handoff to the first screen has no color
flash.

The logo is the official artwork, copied from the website assets without
changes. Launcher icons use a square crop of the same artwork.
