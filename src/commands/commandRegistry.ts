// The command registry. Every command the prompt accepts is described here.

export type CommandDef = {
  name: string
  usage: string
  description: string
  /** Values accepted after the command name, used by Tab completion. */
  options?: string[]
  /** True when the command also takes free text (like a feature topic). */
  optionalArg?: boolean
}

export const commandRegistry: CommandDef[] = [
  { name: 'help', usage: 'help', description: 'show the command list' },
  { name: 'home', usage: 'home', description: 'return to the terminal home' },
  { name: 'about', usage: 'about', description: 'open About' },
  { name: 'features', usage: 'features [topic]', description: 'open Features (topics: messaging, files, connection, platforms, privacy)', options: ['messaging', 'files', 'connection', 'platforms', 'privacy'], optionalArg: true },
  { name: 'network', usage: 'network', description: 'open Network' },
  { name: 'security', usage: 'security', description: 'open Security' },
  { name: 'download', usage: 'download', description: 'open Download' },
  { name: 'creator', usage: 'creator', description: 'show the creator' },
  { name: 'version', usage: 'version', description: 'show the website build version' },
  { name: 'clear', usage: 'clear', description: 'clear the terminal output' },
  { name: 'theme', usage: 'theme <orange|green|white>', description: 'set the terminal theme', options: ['orange', 'green', 'white'] },
  { name: 'intro', usage: 'intro', description: 'replay the opening sequence' },
  { name: 'fx', usage: 'fx <on|off>', description: 'turn CRT effects on or off', options: ['on', 'off'] },
]

export const commandNames = commandRegistry.map((c) => c.name)

/**
 * Tab completion. Returns the completed input, or null when nothing matches.
 * A command name completes on its own; arguments complete from the options list.
 */
export function completeInput(raw: string): string | null {
  const value = raw.trimStart()
  if (!value) return null
  const parts = value.split(/\s+/)
  const lower = value.toLowerCase()

  if (parts.length === 1) {
    const matches = commandNames.filter((n) => n.startsWith(lower))
    if (matches.length === 0) return null
    if (matches.length === 1 || matches.includes(lower)) return matches[0] + ' '
    // Several matches: complete the shared prefix, or show the first one.
    return matches[0] + ' '
  }

  const def = commandRegistry.find((c) => c.name === parts[0].toLowerCase())
  if (!def?.options) return null
  const arg = parts.slice(1).join(' ').toLowerCase()
  const argMatches = def.options.filter((o) => o.startsWith(arg))
  if (argMatches.length === 0) return null
  return `${parts[0].toLowerCase()} ${argMatches[0]}`
}
