import { ArrowRight } from 'lucide-react'
import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { Button } from '../components/ui/Button'
import { Input } from '../components/ui/Input'
import { api, ApiError, type EmailChallenge } from '../lib/api'

export function LoginPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const { session, login, register } = useAuth()
  const [mode, setMode] = useState<'login' | 'register' | 'reset'>('login')
  const [identifier, setIdentifier] = useState('')
  const [email, setEmail] = useState('')
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [confirmation, setConfirmation] = useState('')
  const [code, setCode] = useState('')
  const [challenge, setChallenge] = useState<EmailChallenge | null>(null)
  const [resendUntil, setResendUntil] = useState(0)
  const [now, setNow] = useState(() => Date.now())
  const [notice, setNotice] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const activeRequest = useRef(false)
  const [cooldowns, setCooldowns] = useState({ login: 0, register: 0, reset: 0 })
  const coolingDown = cooldowns[mode] !== 0

  useEffect(() => {
    const expire = () => setCooldowns((current) => {
      const now = Date.now()
      const next = { login: current.login > now ? current.login : 0,
        register: current.register > now ? current.register : 0, reset: current.reset > now ? current.reset : 0 }
      return next.login === current.login && next.register === current.register && next.reset === current.reset ? current : next
    })
    const pending = Object.values(cooldowns).filter(Boolean)
    const timer = pending.length ? window.setTimeout(expire,
      Math.min(3_600_000, Math.max(0, Math.min(...pending) - Date.now()))) : undefined
    window.addEventListener('focus', expire)
    return () => { window.clearTimeout(timer); window.removeEventListener('focus', expire) }
  }, [cooldowns])

  useEffect(() => {
    if (!challenge) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [challenge])

  function changeMode(next: 'login' | 'register' | 'reset') {
    if (activeRequest.current) return
    setMode(next)
    setChallenge(null); setCode(''); setNotice('')
    setError('')
  }

  const requestedPath = (
    location.state
    && typeof location.state === 'object'
    && 'from' in location.state
    && typeof location.state.from === 'string'
    && location.state.from.startsWith('/')
    && !location.state.from.startsWith('//')
  ) ? location.state.from : '/'

  if (session) return <Navigate to={requestedPath} replace />

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (activeRequest.current || cooldowns[mode] > Date.now()) return
    activeRequest.current = true
    setError('')
    setSubmitting(true)
    try {
      if (mode === 'login') {
        await login(identifier, password)
        setPassword('')
        navigate(requestedPath, { replace: true })
      } else if (!challenge) {
        const next = await api.startEmail(email, mode === 'register' ? 'SIGNUP' : 'RESET')
        setChallenge(next); setCode(''); setNow(Date.now())
        setResendUntil(Date.now() + next.retry_after * 1000)
      } else if (mode === 'register') {
        await register(email, username, password, { challenge_id: challenge.challenge_id, verification_code: code })
        setPassword(''); setCode('')
        navigate(requestedPath, { replace: true })
      } else {
        await api.resetPassword({ challenge_id: challenge.challenge_id, verification_code: code }, password, confirmation)
        setChallenge(null); setCode(''); setPassword(''); setConfirmation(''); setMode('login')
        setNotice('Password updated. Sign in with your new password.')
      }
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 429) {
        const seconds = Math.min(3600, Math.max(1, caught.retryAfterSeconds ?? 60))
        const until = Date.now() + seconds * 1000
        setCooldowns((current) => ({ ...current, [mode]: until }))
      }
      setError(caught instanceof ApiError ? caught.message : 'Something went wrong. Please try again.')
    } finally {
      activeRequest.current = false
      setSubmitting(false)
    }
  }

  async function resend() {
    if (activeRequest.current || Date.now() < resendUntil) return
    activeRequest.current = true; setSubmitting(true); setError('')
    try {
      const next = await api.startEmail(email, mode === 'register' ? 'SIGNUP' : 'RESET')
      setChallenge(next); setCode(''); setResendUntil(Date.now() + next.retry_after * 1000)
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 429)
        setResendUntil(Date.now() + (caught.retryAfterSeconds ?? 60) * 1000)
      setError(caught instanceof ApiError ? caught.message : 'Please try again.')
    } finally { activeRequest.current = false; setSubmitting(false); setNow(Date.now()) }
  }
  const resendSeconds = Math.max(0, Math.ceil((resendUntil - now) / 1000))

  return (
    <main className="grid min-h-screen bg-[var(--paper)] lg:grid-cols-[minmax(0,1.2fr)_minmax(420px,0.8fr)]">
      <section className="relative flex min-h-[40vh] flex-col overflow-hidden border-b border-black p-7 lg:min-h-screen lg:border-r lg:border-b-0 lg:p-12 xl:p-16">
        <div className="relative z-10">
          <span className="font-serif text-2xl font-black tracking-[-0.045em]">FrameLESS</span>
        </div>
        <div className="relative z-10 my-auto max-w-4xl py-14 lg:py-0">
          <h1 className="font-serif text-[clamp(3rem,7vw,7.5rem)] font-black leading-[0.9] tracking-[-0.065em]">
            Read beyond<br />the frame.
          </h1>
          <p className="mt-7 text-sm font-semibold uppercase tracking-[0.16em] text-zinc-500">One story. More than one frame.</p>
        </div>
        <div className="absolute -right-32 top-1/3 size-[520px] rounded-full border border-zinc-300 opacity-60" />
        <div className="absolute -right-12 top-1/3 size-[320px] rounded-full border border-zinc-300 opacity-60" />
      </section>

      <section className="flex items-center justify-center px-6 py-14 sm:px-12 lg:px-16">
        <div className="w-full max-w-md">
          <div className="mb-8">
            <h2 className="font-serif text-4xl font-black tracking-[-0.04em]">
              {challenge ? 'Check your email.' : mode === 'login' ? 'Welcome back.' : mode === 'reset' ? 'Reset password.' : 'Join FrameLESS.'}
            </h2>
          </div>
          <div className="mb-7 grid grid-cols-2 border-b border-zinc-300 text-sm font-bold">
            <button disabled={submitting} className={mode === 'login' ? 'border-b-2 border-black py-3 text-black' : 'py-3 text-zinc-400'} onClick={() => changeMode('login')}>Sign in</button>
            <button disabled={submitting} className={mode === 'register' ? 'border-b-2 border-black py-3 text-black' : 'py-3 text-zinc-400'} onClick={() => changeMode('register')}>Create account</button>
          </div>
          <form className="space-y-4" onSubmit={submit}>
            {challenge ? (
              <>
                <p className="text-sm leading-6 text-zinc-500">Enter the six-digit code sent to<br /><strong className="font-semibold text-zinc-900">{email}</strong></p>
                <label className="form-label">Verification code<Input value={code} onChange={(e) => setCode(e.target.value.replace(/[^0-9]/g, '').slice(0, 6))} inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required autoFocus className="text-xl tracking-[0.3em]" /></label>
                <p className="text-xs text-zinc-500">The code expires in 10 minutes. Check your spam folder too.</p>
              </>
            ) : mode === 'login' ? (
              <label className="form-label">Email or username<Input value={identifier} onChange={(e) => setIdentifier(e.target.value)} autoComplete="username" required /></label>
            ) : (
              <>
                <label className="form-label">Email<Input type="email" value={email} onChange={(e) => setEmail(e.target.value)} autoComplete="email" required /></label>
                {mode === 'register' && <label className="form-label">Username<Input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" minLength={3} required /></label>}
              </>
            )}
            {(mode === 'login' || (mode === 'register' && !challenge) || (mode === 'reset' && challenge)) && <label className="form-label">Password<Input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete={mode === 'login' ? 'current-password' : 'new-password'} minLength={mode === 'login' ? undefined : 10} maxLength={mode === 'login' ? undefined : 128} required /></label>}
            {mode === 'reset' && challenge && <label className="form-label">Confirm password<Input type="password" value={confirmation} onChange={(e) => setConfirmation(e.target.value)} autoComplete="new-password" required /></label>}
            {notice && <p className="text-sm text-zinc-600" role="status">{notice}</p>}
            {(error || coolingDown) && <p className="border-l-2 border-red-600 pl-3 text-sm text-red-700" role="alert">{coolingDown ? 'Too many attempts. Please try again shortly.' : error}</p>}
            <Button className="mt-2 w-full" type="submit" disabled={submitting || coolingDown}>
              {submitting ? 'Checking…' : mode === 'login' ? 'Sign in' : !challenge ? 'Send verification code' : mode === 'register' ? 'Verify and create account' : 'Reset password'} <ArrowRight size={17} />
            </Button>
          </form>
          {challenge && <div className="mt-4 flex flex-wrap items-center justify-between gap-3 text-sm">
            <button disabled={submitting} className="min-h-12 font-semibold underline underline-offset-4" onClick={() => { setChallenge(null); setCode(''); setError('') }}>Back to details</button>
            <button disabled={submitting || resendSeconds > 0} className="min-h-12 font-semibold disabled:text-zinc-400" onClick={() => void resend()}>{resendSeconds > 0 ? `Resend in ${resendSeconds}s` : 'Resend code'}</button>
          </div>}
          {mode === 'login' && <button className="mt-4 min-h-12 text-sm font-semibold underline underline-offset-4" disabled={submitting} onClick={() => { changeMode('reset'); setPassword(''); setConfirmation('') }}>Forgot password?</button>}
          {mode === 'reset' && !challenge && <p className="mt-4 text-xs leading-5 text-zinc-500">Use an email you have verified with FrameLESS. Existing accounts can still sign in as before and verify their email in the Android app’s MY page.</p>}
          <Link to={requestedPath} className="mt-6 block text-center text-sm font-bold underline underline-offset-4">
            Continue without signing in
          </Link>
        </div>
      </section>
    </main>
  )
}
