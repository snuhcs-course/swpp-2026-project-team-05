import { useEffect, useRef, useState } from 'react'
import { api, type SocialChallenge } from '../lib/api'
import { usePreferences } from '../lib/preferences'

/** The parts of Google Identity Services (https://accounts.google.com/gsi/client) this page uses. */
interface GoogleIdentity {
  accounts: {
    id: {
      initialize: (config: {
        client_id: string
        nonce: string
        callback: (response: { credential?: string }) => void
        auto_select?: boolean
        cancel_on_tap_outside?: boolean
        ux_mode?: 'popup' | 'redirect'
        itp_support?: boolean
      }) => void
      renderButton: (parent: HTMLElement, options: Record<string, string | number>) => void
    }
  }
}

declare global {
  interface Window { google?: GoogleIdentity }
}

const GSI_SRC = 'https://accounts.google.com/gsi/client'
/** Challenges live five minutes on the server; take a fresh one before that. */
const CHALLENGE_REFRESH_MS = 4 * 60 * 1000

let loading: Promise<GoogleIdentity> | null = null

function loadGoogleIdentity(): Promise<GoogleIdentity> {
  if (window.google?.accounts?.id) return Promise.resolve(window.google)
  loading ??= new Promise<GoogleIdentity>((resolve, reject) => {
    const script = document.createElement('script')
    script.src = GSI_SRC
    script.async = true
    script.onload = () => {
      if (window.google?.accounts?.id) resolve(window.google)
      else { loading = null; reject(new Error('Google Identity Services did not start')) }
    }
    script.onerror = () => {
      loading = null
      script.remove()
      reject(new Error('Google Identity Services could not be loaded'))
    }
    document.head.appendChild(script)
  })
  return loading
}

function prefersDark(theme: string) {
  if (theme === 'dark') return true
  if (theme === 'light') return false
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-color-scheme: dark)').matches
}

/**
 * Google sign-in for the web, mirroring the app's SocialSignInClient: take a single-use challenge from
 * /api/v1/auth/social/challenge, ask Google for an ID token bound to its nonce, and hand both to `onCredential`.
 * The rendered button is Google's own; a new challenge replaces each used or expiring one.
 */
export function GoogleSignInButton({ disabled, onCredential }: {
  disabled: boolean
  onCredential: (challengeId: string, idToken: string) => Promise<unknown>
}) {
  const container = useRef<HTMLDivElement>(null)
  const latest = useRef(onCredential)
  const { theme } = usePreferences()
  const dark = prefersDark(theme)
  const [attempt, setAttempt] = useState(0)
  const [ready, setReady] = useState<{ google: GoogleIdentity; challenge: SocialChallenge } | null>(null)
  const [failed, setFailed] = useState(false)

  useEffect(() => { latest.current = onCredential }, [onCredential])

  useEffect(() => {
    let cancelled = false
    Promise.all([loadGoogleIdentity(), api.socialChallenge('GOOGLE')])
      .then(([google, challenge]) => { if (!cancelled) { setReady({ google, challenge }); setFailed(false) } })
      .catch(() => { if (!cancelled) { setReady(null); setFailed(true) } })
    return () => { cancelled = true }
  }, [attempt])

  useEffect(() => {
    if (!ready) return
    const timer = window.setTimeout(() => setAttempt((count) => count + 1), CHALLENGE_REFRESH_MS)
    return () => window.clearTimeout(timer)
  }, [ready])

  useEffect(() => {
    const parent = container.current
    if (!ready || !parent) return
    const { google, challenge } = ready
    google.accounts.id.initialize({
      client_id: challenge.client_id,
      nonce: challenge.nonce,
      auto_select: false,
      cancel_on_tap_outside: true,
      ux_mode: 'popup',
      itp_support: true,
      callback: ({ credential }) => {
        if (!credential) return
        // The challenge is single-use: whatever happens next, the button needs a new one.
        void latest.current(challenge.challenge_id, credential).finally(() => setAttempt((count) => count + 1))
      },
    })
    parent.replaceChildren()
    google.accounts.id.renderButton(parent, {
      type: 'standard',
      theme: dark ? 'filled_black' : 'outline',
      size: 'large',
      text: 'continue_with',
      shape: 'rectangular',
      logo_alignment: 'center',
      locale: 'ko',
      width: Math.max(200, Math.min(400, parent.offsetWidth || 400)),
    })
  }, [ready, dark])

  if (failed) {
    return (
      <button
        type="button"
        onClick={() => { setFailed(false); setAttempt((count) => count + 1) }}
        className="w-full rounded-[13px] py-3 text-xs text-[var(--muted)] hover:bg-[var(--inset)]"
      >다른 로그인 방법 다시 불러오기</button>
    )
  }
  return (
    <div
      aria-busy={!ready}
      className={disabled ? 'pointer-events-none opacity-55' : undefined}
    >
      <div ref={container} data-testid="google-sign-in" className="flex min-h-11 w-full justify-center" />
    </div>
  )
}
