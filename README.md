# STAR COMMUNICATIONS

**CONNECT LOCALLY. COMMUNICATE FREELY.**  
Created by ISMAEEL M.

The official product site for STAR COMMUNICATIONS, a local-first communication
product for nearby devices. The site presents itself as a vintage orange CRT
terminal: an official logo splash screen, a working command terminal, a
feature navigator, and pages for Features, Network, Security, Download and
About.

## Run it

```sh
bun install
bun run dev        # Vite dev server with the Worker in workerd
bun run build      # client assets + Worker bundle in dist/
bun run typecheck  # tsc --noEmit
bun run preview    # serve the production build
```

## What is real, and what is not

- The terminal commands work. The feature navigator, history, Tab completion,
  themes and CRT effects toggle all work and are saved in localStorage.
- The Network diagram is a **simulation for illustration**. The site never
  scans Wi-Fi, detects nearby devices, or opens a network connection.
- The site does not run a messaging engine. No messages, files or accounts.
- Feature, security and download pages show honest status labels.
  `BUILT · INTERNAL` means a feature is in the internal Android test build,
  not in a public release. `PLANNED` items are not built yet.
- The Download page lists Android test builds from oldest to newest, with the
  APK file and SHA-256 checksum for each build. Test builds are debug-signed
  and are not a store release. No stable public release exists yet.

## Structure

```text
public/
  downloads/android/                     versioned Android test APK files
  images/star-communications-logo.webp   official logo (original artwork)
  favicon/                               cropped favicon sizes
  fonts/                                 self-hosted Silkscreen (pixel type), VT323 + IBM Plex Mono
src/
  components/   SplashScreen, Logo, CRTScreen, TerminalWindow, CommandInput,
                TerminalOutput, FeatureNavigator, NetworkDiagram,
                ThemeSwitcher, SiteHeader, SiteFooter, PageShell, ...
  sections/     Home, Features, Network, Security, Download, About, NotFound
  commands/     commandRegistry.ts (list, Tab completion) and
                commandHandlers.ts (executeCommand)
  hooks/        useStar (theme, FX, intro), useReducedMotion, promptFocus
  data/         all copy, features, platforms, security items, roadmap
  styles/       globals.css (tokens, themes, CRT effects, responsive layout)
  worker/       Hono Worker: /api/health + SPA asset fallback
```

## Terminal commands

`help`, `home`, `about`, `features [topic]`, `network`, `security`, `download`,
`creator`, `version`, `clear`, `theme <orange|green|white>`, `intro`,
`fx <on|off>`.

Keys: `/` focuses the prompt, `Tab` completes, `Up/Down` browse history while
typing (and change the selected feature when the prompt is not focused),
`Enter` runs a command or opens the selected feature, `Escape` returns home.

## Themes and effects

Orange CRT is the default. Green CRT and White CRT are available from the
header, the footer or the `theme` command. `CRT FX` in the footer (or
`fx on|off`) turns scanlines, the scan beam, flicker and glow off. Reduced
motion (`prefers-reduced-motion`) keeps every animation and page transition
off, shows all content at once, and skips the opening splash on first load.
Replaying the intro then shows it as a still screen.

## Type

Interface labels, buttons, nav, terminal boot text and headings use the retro
pixel font Silkscreen. Long body copy, ASCII art and terminal output stay in
IBM Plex Mono for easy reading. All three fonts are self-hosted.

## Logo

`public/images/star-communications-logo.webp` is the official logo, used
unchanged at its original aspect ratio with `object-fit: contain` in the
splash screen, header, home introduction, About page and footer. The favicon
is a cropped square of the mark.

## Deploy

`vite build` outputs the client to `dist/client` and the Worker bundle under
`dist/`. `deploy.json` points at that output for Cloudflare Sites deployment.

For Vercel, `vercel.json` serves `dist/client` and rewrites app routes to
`index.html`. Run `vercel --prod` from the project root to deploy.
