// Lets "/" focus the prompt even when the app must navigate home first.
let pending = false
const EVENT = 'star:focus-input'

export function requestPromptFocus() {
  pending = true
  // If the prompt is already mounted, focus it now.
  window.setTimeout(() => window.dispatchEvent(new Event(EVENT)), 0)
}

export function promptFocusEvent() {
  return EVENT
}

/** True once after a request, so a newly mounted prompt can take focus. */
export function consumePromptFocus() {
  if (!pending) return false
  pending = false
  return true
}
