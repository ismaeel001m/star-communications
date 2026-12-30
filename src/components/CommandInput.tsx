import { forwardRef, useEffect, useImperativeHandle, useRef, useState, type KeyboardEvent } from 'react'

import { completeInput } from '../commands/commandRegistry'
import { terminalIntro } from '../data/content'
import { cx } from '../hooks/cx'
import { consumePromptFocus, promptFocusEvent } from '../hooks/promptFocus'

type Props = {
  prompt: string
  history: string[]
  onSubmit: (raw: string) => void
}

/**
 * The working command prompt: Enter runs, Up/Down browse history, Tab
 * completes, Escape blurs, "/" focuses from anywhere on the site.
 */
export const CommandInput = forwardRef<HTMLInputElement, Props>(function CommandInput({ prompt, history, onSubmit }, ref) {
  const [value, setValue] = useState('')
  const [histIndex, setHistIndex] = useState<number | null>(null)
  const [focused, setFocused] = useState(false)
  const innerRef = useRef<HTMLInputElement>(null)
  const draft = useRef('')

  useImperativeHandle(ref, () => innerRef.current as HTMLInputElement)

  // App dispatches this event after "/" so the prompt gets focus on Home.
  useEffect(() => {
    const focus = () => {
      consumePromptFocus()
      innerRef.current?.focus({ preventScroll: false })
    }
    if (consumePromptFocus()) innerRef.current?.focus({ preventScroll: false })
    window.addEventListener(promptFocusEvent(), focus)
    return () => window.removeEventListener(promptFocusEvent(), focus)
  }, [])

  const submit = () => {
    const raw = value.trim()
    if (!raw) return
    onSubmit(raw)
    setValue('')
    setHistIndex(null)
    draft.current = ''
  }

  const onKeyDown = (e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === 'Enter') {
      e.preventDefault()
      submit()
      return
    }
    if (e.key === 'ArrowUp') {
      if (history.length === 0) return
      e.preventDefault()
      if (histIndex === null) {
        draft.current = value
        const next = history.length - 1
        setHistIndex(next)
        setValue(history[next])
      } else if (histIndex > 0) {
        setHistIndex(histIndex - 1)
        setValue(history[histIndex - 1])
      }
      return
    }
    if (e.key === 'ArrowDown') {
      if (histIndex === null) return
      e.preventDefault()
      if (histIndex >= history.length - 1) {
        setHistIndex(null)
        setValue(draft.current)
      } else {
        setHistIndex(histIndex + 1)
        setValue(history[histIndex + 1])
      }
      return
    }
    if (e.key === 'Tab') {
      e.preventDefault()
      const completed = completeInput(value)
      if (completed !== null) {
        setValue(completed)
        setHistIndex(null)
      }
      return
    }
    if (e.key === 'Escape') {
      // Let Escape bubble to the app shortcut, but leave the field first.
      innerRef.current?.blur()
    }
  }

  return (
    <form
      className="cmd-form"
      onSubmit={(e) => {
        e.preventDefault()
        submit()
      }}
    >
      <label htmlFor="star-command" className="sr-only">
        STAR COMMUNICATIONS command input
      </label>
      <div className="cmd-row">
        <span className="cmd-prompt" aria-hidden="true">
          {prompt}
        </span>
        <div className="cmd-field">
          {!value && !focused && <span className="cmd-ghost-cursor" aria-hidden="true" />}
          <input
            ref={innerRef}
            id="star-command"
            className="cmd-input"
            type="text"
            value={value}
            onChange={(e) => {
              setValue(e.target.value)
              setHistIndex(null)
            }}
            onKeyDown={onKeyDown}
            onFocus={() => setFocused(true)}
            onBlur={() => setFocused(false)}
            placeholder={terminalIntro.placeholder}
            aria-label="Type a command and press Enter. Type help for the command list."
            aria-describedby="star-command-hint"
            autoComplete="off"
            autoCorrect="off"
            autoCapitalize="off"
            spellCheck={false}
            enterKeyHint="send"
            maxLength={160}
          />
        </div>
        <button type="submit" className="cmd-send" disabled={!value.trim()} aria-label="Run command">
          RUN <span aria-hidden="true">&#8629;</span>
        </button>
      </div>
      <p id="star-command-hint" className={cx('cmd-hint', focused && 'cmd-hint--focus')}>
        {terminalIntro.hint}
      </p>
    </form>
  )
})
