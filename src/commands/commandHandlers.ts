import { brand, features } from '../data/content'
import { commandRegistry } from './commandRegistry'
import type { ThemeId } from '../hooks/useStar'

export type OutputKind = 'output' | 'error' | 'success' | 'muted' | 'accent'

export type OutputLine = {
  text: string
  kind?: OutputKind
}

export type CommandContext = {
  route: string
  theme: ThemeId
  fx: boolean
  navigate: (to: string) => void
  setTheme: (theme: ThemeId) => void
  setFx: (on: boolean) => void
  replayIntro: () => void
}

export type CommandResult = {
  lines: OutputLine[]
  /** Clear the terminal before showing these lines. */
  reset?: boolean
}

const usageError = (text: string): CommandResult => ({ lines: [{ text, kind: 'error' }] })

function helpResult(): CommandResult {
  const lines: OutputLine[] = [{ text: 'AVAILABLE COMMANDS', kind: 'accent' }]
  const width = Math.max(...commandRegistry.map((c) => c.usage.length))
  for (const c of commandRegistry) {
    lines.push({ text: `  ${c.usage.padEnd(width)}  ${c.description}` })
  }
  lines.push({ text: '', kind: 'muted' })
  lines.push({ text: 'TAB COMPLETES COMMANDS. UP/DOWN BROWSES HISTORY. / FOCUSES THE PROMPT.', kind: 'muted' })
  return { lines }
}

/** Executes one command line. Never throws; errors come back as output lines. */
export function executeCommand(raw: string, ctx: CommandContext): CommandResult {
  const input = raw.trim()
  if (!input) return { lines: [] }

  const parts = input.replace(/\s+/g, ' ').split(' ')
  const cmd = parts[0].toLowerCase()
  const arg = parts[1]?.toLowerCase()
  const extra = parts.length > 2

  switch (cmd) {
    case 'help':
      return helpResult()

    case 'home':
      if (ctx.route === '/') return { lines: [{ text: 'YOU ARE ALREADY AT STAR://HOME.', kind: 'muted' }] }
      ctx.navigate('/')
      return { lines: [{ text: 'ROUTING TO STAR://HOME ...', kind: 'success' }] }

    case 'about':
      ctx.navigate('/about')
      return { lines: [{ text: 'OPENING STAR://ABOUT ...', kind: 'success' }] }

    case 'features': {
      if (!arg) {
        ctx.navigate('/features')
        return { lines: [{ text: 'OPENING STAR://FEATURES ...', kind: 'success' }] }
      }
      if (extra) return usageError("ERROR: TOO MANY ARGUMENTS. USAGE: 'features [topic]'.")
      const match = features.find((f) => f.id === arg)
      if (!match) {
        return usageError(`ERROR: UNKNOWN FEATURE '${arg.toUpperCase()}'. TOPICS: ${features.map((f) => f.id).join(', ')}.`)
      }
      ctx.navigate(`/features#${match.id}`)
      return { lines: [{ text: `OPENING FEATURE ${match.num}: ${match.label} ...`, kind: 'success' }] }
    }

    case 'network':
      ctx.navigate('/network')
      return { lines: [{ text: 'OPENING STAR://NETWORK ...', kind: 'success' }] }

    case 'security':
      ctx.navigate('/security')
      return { lines: [{ text: 'OPENING STAR://SECURITY ...', kind: 'success' }] }

    case 'download':
      ctx.navigate('/download')
      return { lines: [{ text: 'OPENING STAR://DOWNLOAD ...', kind: 'success' }] }

    case 'creator':
      return {
        lines: [
          { text: 'CREATOR: ISMAEEL M', kind: 'accent' },
          { text: 'DESIGNER AND DEVELOPER OF STAR COMMUNICATIONS.' },
          { text: 'VISION: NEARBY DEVICES SHOULD BE ABLE TO TALK WITHOUT THE INTERNET.' },
          { text: 'TYPE ABOUT OR OPEN STAR://ABOUT FOR MORE.', kind: 'muted' },
        ],
      }

    case 'version':
      return {
        lines: [
          { text: `${brand.name} / WEBSITE BUILD ${brand.version}`, kind: 'accent' },
          { text: 'STATION: OFFICIAL PRODUCT SITE (MARKETING ONLY)' },
          { text: 'APP STATUS: ANDROID TEST BUILDS AVAILABLE / NO STABLE RELEASE YET' },
          { text: 'MODE: LOCAL-FIRST / PRIVACY-FIRST', kind: 'muted' },
        ],
      }

    case 'clear':
      return { lines: [], reset: true }

    case 'theme': {
      if (!arg) {
        return { lines: [{ text: `CURRENT THEME: ${ctx.theme.toUpperCase()} CRT. USAGE: 'theme orange|green|white'.`, kind: 'muted' }] }
      }
      if (extra || (arg !== 'orange' && arg !== 'green' && arg !== 'white')) {
        return usageError("ERROR: UNKNOWN THEME. USAGE: 'theme orange|green|white'.")
      }
      if (arg === ctx.theme) return { lines: [{ text: `THEME IS ALREADY ${arg.toUpperCase()} CRT.`, kind: 'muted' }] }
      ctx.setTheme(arg)
      return { lines: [{ text: `PHOSPHOR CHANGED: ${arg.toUpperCase()} CRT.`, kind: 'success' }] }
    }

    case 'intro':
      ctx.replayIntro()
      return { lines: [{ text: 'REPLAYING OPENING SEQUENCE ...', kind: 'success' }] }

    case 'fx': {
      if (!arg) {
        return { lines: [{ text: `CRT EFFECTS: ${ctx.fx ? 'ON' : 'OFF'}. USAGE: 'fx on|off'.`, kind: 'muted' }] }
      }
      if (extra || (arg !== 'on' && arg !== 'off')) {
        return usageError("ERROR: USAGE IS 'fx on|off'.")
      }
      const on = arg === 'on'
      if (on === ctx.fx) return { lines: [{ text: `CRT EFFECTS ARE ALREADY ${arg.toUpperCase()}.`, kind: 'muted' }] }
      ctx.setFx(on)
      return { lines: [{ text: `CRT EFFECTS: ${arg.toUpperCase()}.`, kind: 'success' }] }
    }

    default:
      return {
        lines: [
          { text: `ERROR: UNKNOWN COMMAND '${input.toUpperCase()}'.`, kind: 'error' },
          { text: "TYPE 'HELP' TO LIST AVAILABLE COMMANDS.", kind: 'muted' },
        ],
      }
  }
}
