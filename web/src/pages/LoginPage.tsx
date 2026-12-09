import { ArrowLeft } from 'lucide-react'
import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { Link, Navigate, useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { AuthDivider, AuthField, AuthMessage, AuthPrimaryButton, BrandRow, PasswordField } from '../components/AuthForm'
import { GoogleSignInButton } from '../components/GoogleSignInButton'
import { api, ApiError, type AuthOptions, type EmailChallenge } from '../lib/api'

type Mode = 'login' | 'register' | 'reset'

const COOLDOWN_MESSAGE = '요청이 많아요. 잠시 후 다시 시도해 주세요.'
const GENERIC_ERROR = '요청을 처리하지 못했어요. 다시 시도해 주세요.'

/** The app's LoginScreen, RegistrationScreen, PasswordRecoveryScreen and EmailCodeScreen on one route. */
export function LoginPage() {
  const location = useLocation()
  const navigate = useNavigate()
  const { session, login, register, socialLogin } = useAuth()
  const [mode, setMode] = useState<Mode>('login')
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
  const [fields, setFields] = useState<Record<string, string>>({})
  const [submitting, setSubmitting] = useState(false)
  const [options, setOptions] = useState<AuthOptions | null>(null)
  const [optionsFailed, setOptionsFailed] = useState(false)
  const activeRequest = useRef(false)
  const [cooldowns, setCooldowns] = useState({ login: 0, register: 0, reset: 0 })
  const coolingDown = cooldowns[mode] !== 0

  const fetchOptions = useCallback(() => {
    api.authOptions().then((next) => { setOptions(next); setOptionsFailed(false) }, () => setOptionsFailed(true))
  }, [])
  useEffect(fetchOptions, [fetchOptions])
  const loadOptions = () => { setOptionsFailed(false); fetchOptions() }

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

  function changeMode(next: Mode) {
    if (activeRequest.current) return
    setMode(next)
    setChallenge(null); setCode(''); setNotice('')
    setError(''); setFields({})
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

  function fail(caught: unknown) {
    setFields(caught instanceof ApiError ? caught.fields : {})
    setError(caught instanceof ApiError ? caught.message : GENERIC_ERROR)
  }

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (activeRequest.current || cooldowns[mode] > Date.now()) return
    if (mode === 'register' && !challenge && password !== confirmation) {
      setError(''); setFields({ password_confirmation: '비밀번호가 일치하지 않습니다.' })
      return
    }
    activeRequest.current = true
    setError(''); setFields({}); setNotice('')
    setSubmitting(true)
    try {
      if (mode === 'login') {
        await login(identifier.trim(), password)
        setPassword('')
        navigate(requestedPath, { replace: true })
      } else if (!challenge) {
        const next = await api.startEmail(email, mode === 'register' ? 'SIGNUP' : 'RESET')
        setChallenge(next); setCode(''); setNow(Date.now())
        setResendUntil(Date.now() + next.retry_after * 1000)
      } else if (mode === 'register') {
        await register(email, username, password, { challenge_id: challenge.challenge_id, verification_code: code })
        setPassword(''); setConfirmation(''); setCode('')
        navigate(requestedPath, { replace: true })
      } else {
        await api.resetPassword({ challenge_id: challenge.challenge_id, verification_code: code }, password, confirmation)
        setChallenge(null); setCode(''); setPassword(''); setConfirmation(''); setMode('login')
        setNotice('비밀번호를 변경했어요. 새 비밀번호로 로그인해 주세요.')
      }
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 429) {
        const seconds = Math.min(3600, Math.max(1, caught.retryAfterSeconds ?? 60))
        const until = Date.now() + seconds * 1000
        setCooldowns((current) => ({ ...current, [mode]: until }))
      }
      fail(caught)
    } finally {
      activeRequest.current = false
      setSubmitting(false)
    }
  }

  async function resend() {
    if (activeRequest.current || Date.now() < resendUntil) return
    activeRequest.current = true; setSubmitting(true); setError(''); setFields({})
    try {
      const next = await api.startEmail(email, mode === 'register' ? 'SIGNUP' : 'RESET')
      setChallenge(next); setCode(''); setResendUntil(Date.now() + next.retry_after * 1000)
    } catch (caught) {
      if (caught instanceof ApiError && caught.status === 429)
        setResendUntil(Date.now() + (caught.retryAfterSeconds ?? 60) * 1000)
      fail(caught)
    } finally { activeRequest.current = false; setSubmitting(false); setNow(Date.now()) }
  }

  async function social(challengeId: string, idToken: string) {
    if (activeRequest.current) return
    activeRequest.current = true
    setError(''); setFields({}); setNotice('')
    setSubmitting(true)
    try {
      await socialLogin(challengeId, idToken)
      navigate(requestedPath, { replace: true })
    } catch (caught) {
      fail(caught)
    } finally {
      activeRequest.current = false
      setSubmitting(false)
    }
  }

  const resendSeconds = Math.max(0, Math.ceil((resendUntil - now) / 1000))
  const fieldSummary = Object.values(fields).join(' ')
  const shownError = coolingDown ? COOLDOWN_MESSAGE : error

  const providers = mode !== 'reset' && (
    <>
      {options?.google_client_id && <>
        <GoogleSignInButton disabled={submitting} onCredential={social} />
        <AuthDivider label={mode === 'login' ? '또는 이메일로 로그인' : '또는 이메일로 가입'} />
      </>}
      {optionsFailed && (
        <button type="button" disabled={submitting} onClick={loadOptions}
          className="mb-3 rounded-lg px-2 py-2 text-xs text-[var(--muted)] hover:bg-[var(--inset)]">
          다른 로그인 방법 다시 불러오기
        </button>
      )}
    </>
  )

  if (challenge) {
    const purpose = mode === 'register' ? 'SIGNUP' : 'RESET'
    return (
      <AuthFrame>
        <Heading title="이메일을 확인해 주세요" description="아래 주소로 보낸 인증번호 6자리를 입력해 주세요."
          onBack={() => { if (!activeRequest.current) { setChallenge(null); setCode(''); setError(''); setFields({}) } }}
          disabled={submitting} />
        <p className="mb-6 break-all text-base font-semibold leading-6">{email}</p>
        <form onSubmit={submit}>
          <AuthField label="인증번호" placeholder="6자리 숫자" value={code}
            onChange={(event) => setCode(event.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
            inputMode="numeric" autoComplete="one-time-code" pattern="[0-9]{6}" maxLength={6} required autoFocus
            disabled={submitting} className="text-2xl font-medium tracking-[0.3em] placeholder:text-[15px] placeholder:tracking-normal" />
          <p className="mt-2.5 text-xs leading-[19px] text-[var(--muted)]">인증번호는 10분 동안 사용할 수 있어요.</p>
          {purpose === 'RESET' && (
            <div className="mt-[22px] grid gap-3">
              <PasswordField label="새 비밀번호" value={password} onChange={(event) => setPassword(event.target.value)}
                autoComplete="new-password" minLength={10} maxLength={128} required disabled={submitting} />
              <PasswordField label="새 비밀번호 확인" value={confirmation} onChange={(event) => setConfirmation(event.target.value)}
                autoComplete="new-password" required disabled={submitting} />
              <p className="text-xs text-[var(--muted)]">10자 이상 · 영문, 숫자, 기호를 조합해 주세요.</p>
            </div>
          )}
          <AuthMessage error={coolingDown ? COOLDOWN_MESSAGE : fieldSummary || error} />
          <div className="mt-[26px]">
            <AuthPrimaryButton loading={submitting} disabled={coolingDown}
              label={submitting ? '확인하는 중…' : purpose === 'SIGNUP' ? '인증하고 가입하기' : '비밀번호 변경'} />
          </div>
        </form>
        <div className="mt-3 flex justify-center">
          <button type="button" disabled={submitting || resendSeconds > 0} onClick={() => void resend()}
            className="rounded-lg px-3 py-2.5 text-[13px] font-medium text-[var(--accent)] hover:bg-[var(--inset)] disabled:text-[var(--muted)] disabled:hover:bg-transparent">
            {resendSeconds > 0 ? `${resendSeconds}초 후 다시 보내기` : '인증번호 다시 보내기'}
          </button>
        </div>
        <p className="text-center text-xs leading-[19px] text-[var(--muted)]">메일이 보이지 않으면 스팸함도 확인해 주세요.</p>
      </AuthFrame>
    )
  }

  if (mode === 'reset') {
    return (
      <AuthFrame>
        <Heading title="비밀번호 재설정" description="이메일 인증을 완료한 계정의 주소를 입력해 주세요."
          onBack={() => changeMode('login')} disabled={submitting} />
        <form onSubmit={submit}>
          <AuthField label="이메일" type="email" value={email} onChange={(event) => setEmail(event.target.value)}
            autoComplete="email" required disabled={submitting} />
          <AuthMessage error={shownError} />
          <div className="mt-6">
            <AuthPrimaryButton loading={submitting} disabled={coolingDown}
              label={submitting ? '인증메일 보내는 중…' : '인증번호 받기'} />
          </div>
        </form>
        <p className="mt-5 text-xs leading-5 text-[var(--muted)]">
          기존 계정은 평소 쓰던 방법으로 계속 로그인할 수 있어요. 이메일 인증은 로그인 후 MY에서 할 수 있어요.
        </p>
      </AuthFrame>
    )
  }

  if (mode === 'register') {
    return (
      <AuthFrame>
        <Heading title="회원가입" description="FrameLESS의 기사와 저장된 분석을 한 계정에서 이어 보세요."
          onBack={() => changeMode('login')} disabled={submitting} />
        {providers}
        <form onSubmit={submit} className="grid gap-2">
          <AuthField label="이메일" type="email" value={email} onChange={(event) => setEmail(event.target.value)}
            autoComplete="email" required disabled={submitting} error={fields.email} />
          <AuthField label="사용자 이름" value={username} onChange={(event) => setUsername(event.target.value)}
            autoComplete="username" minLength={3} maxLength={30} required disabled={submitting} error={fields.username} />
          <PasswordField label="비밀번호" value={password} onChange={(event) => setPassword(event.target.value)}
            autoComplete="new-password" minLength={10} maxLength={128} required disabled={submitting} error={fields.password} />
          <PasswordField label="비밀번호 확인" value={confirmation} onChange={(event) => setConfirmation(event.target.value)}
            autoComplete="new-password" required disabled={submitting} error={fields.password_confirmation} />
          <p className="mt-1 text-[11px] leading-[17px] text-[var(--muted)]">
            10자 이상 · 너무 흔한 비밀번호와 숫자로만 된 비밀번호는 사용할 수 없어요.
          </p>
          {!fieldSummary && <AuthMessage error={shownError} />}
          <div className="mt-[18px]">
            <AuthPrimaryButton loading={submitting} disabled={coolingDown}
              label={submitting ? '처리하는 중…' : '이메일 인증하기'} />
          </div>
        </form>
        <p className="mt-3 flex items-center justify-center text-[13px] text-[var(--muted)]">
          이미 계정이 있나요?
          <button type="button" disabled={submitting} onClick={() => changeMode('login')}
            className="ml-1 rounded-lg px-2 py-2 font-semibold text-[var(--accent)] hover:bg-[var(--inset)]">로그인</button>
        </p>
      </AuthFrame>
    )
  }

  return (
    <AuthFrame>
      <div className="flex items-center">
        <Link to="/" aria-label="FrameLESS 홈"><BrandRow /></Link>
        <Link to={requestedPath} className="ml-auto rounded-lg px-3 py-2 text-[13px] text-[var(--muted)] hover:bg-[var(--inset)]">닫기</Link>
      </div>
      <h1 className="mt-[34px] whitespace-pre-line font-serif text-[28px] font-bold leading-[37px]">{'다른 보도를\n함께 읽는 뉴스'}</h1>
      <p className="mt-2.5 text-[13.5px] leading-[21px] text-[var(--muted)]">관심 언론사의 뉴스와 저장한 기사를 한 계정에서 이어 보세요.</p>
      <div className="mt-[30px]">{providers}</div>
      <form onSubmit={submit}>
        <div className="grid gap-3">
          <AuthField label="이메일 또는 사용자 이름" value={identifier} onChange={(event) => setIdentifier(event.target.value)}
            autoComplete="username" required disabled={submitting} />
          <PasswordField label="비밀번호" value={password} onChange={(event) => setPassword(event.target.value)}
            autoComplete="current-password" required disabled={submitting} />
        </div>
        <div className="flex justify-end">
          <button type="button" disabled={submitting} onClick={() => { changeMode('reset'); setPassword(''); setConfirmation('') }}
            className="mt-1 rounded-lg px-2 py-2 text-xs text-[var(--muted)] hover:bg-[var(--inset)]">비밀번호를 잊었나요?</button>
        </div>
        <AuthMessage error={shownError} notice={notice} />
        <div className="mt-5">
          <AuthPrimaryButton loading={submitting} disabled={coolingDown} label={submitting ? '로그인 중…' : '로그인'} />
        </div>
      </form>
      <p className="mt-3 flex items-center justify-center text-[13px] text-[var(--muted)]">
        계정이 없나요?
        <button type="button" disabled={submitting} onClick={() => changeMode('register')}
          className="ml-1 rounded-lg px-2 py-2 font-semibold text-[var(--accent)] hover:bg-[var(--inset)]">회원가입</button>
      </p>
      <div className="flex justify-center">
        <Link to={requestedPath} className="rounded-lg px-3 py-2 text-[13px] text-[var(--muted)] hover:bg-[var(--inset)]">로그인 없이 둘러보기</Link>
      </div>
    </AuthFrame>
  )
}

/** AuthFrame: one centred column on the page background. */
function AuthFrame({ children }: { children: ReactNode }) {
  return (
    <main className="min-h-screen bg-[var(--bg)] text-[var(--ink)]">
      <div className="mx-auto w-full max-w-[440px] px-6 pb-16 pt-5 sm:pt-12">{children}</div>
    </main>
  )
}

/** OwnershipHeading: back on the left, the compact brand on the right, then the serif title. */
function Heading({ title, description, onBack, disabled }: { title: string; description: string; onBack: () => void; disabled: boolean }) {
  return (
    <>
      <div className="flex items-center">
        <button type="button" aria-label="뒤로" disabled={disabled} onClick={onBack}
          className="-ml-2 grid size-10 place-items-center rounded-full hover:bg-[var(--inset)]">
          <ArrowLeft size={22} aria-hidden />
        </button>
        <span className="ml-auto"><BrandRow compact /></span>
      </div>
      <h1 className="mt-6 font-serif text-[28px] font-bold leading-[37px]">{title}</h1>
      <p className="mb-6 mt-2.5 text-sm leading-[22px] text-[var(--muted)]">{description}</p>
    </>
  )
}
