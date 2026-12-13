const KEY = 'frameless.guest_viewer_id'
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

let memory: string | null = null

function randomUuid(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  const bytes = new Uint8Array(16)
  if (typeof crypto !== 'undefined' && typeof crypto.getRandomValues === 'function') crypto.getRandomValues(bytes)
  else for (let i = 0; i < 16; i++) bytes[i] = Math.floor(Math.random() * 256)
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const hex = Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('')
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`
}

/** The browser's random guest id for recent-view counts (android NewsRepository `guest_viewer_id`): a UUID made once
 * and kept, sent as `X-Guest-Viewer` only while signed out. */
export function guestViewerId(): string {
  try {
    const stored = window.localStorage.getItem(KEY)
    if (stored && UUID.test(stored)) return stored
    const created = randomUuid()
    window.localStorage.setItem(KEY, created)
    return created
  } catch {
    memory ??= randomUuid()
    return memory
  }
}
