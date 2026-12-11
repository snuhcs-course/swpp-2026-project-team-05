import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Check, ChevronRight, LoaderCircle, Plus, Search, UserRound, X } from 'lucide-react'
import { useEffect, useMemo, useState, type FormEvent, type ReactNode } from 'react'
import { Link, Navigate, NavLink, Route, Routes, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { AppShell } from '../components/AppShell'
import { PublisherLogo } from '../components/PublisherLogo'
import { api, ApiError, type AuthMethods, type EmailChallenge } from '../lib/api'
import { resetTutorials, setPreferences, usePreferences, type ThemePreference } from '../lib/preferences'
import { problemReportHref } from '../lib/problemReport'
import type { Publisher } from '../lib/types'
import { cn } from '../lib/utils'

const PRIVACY_CONTACT = 'dl2026team28@gmail.com'
const THEME_LABEL: Record<ThemePreference, string> = { system: '기기 설정', light: '라이트 모드', dark: '다크 모드' }

/** The app's MY tab (android PortalProfileScreen and its sub-screens) as a list beside the chosen page. */
export function MyPage() {
  const { session } = useAuth()
  const viewerId = session?.user.id ?? 'guest'
  const publishers = useQuery({
    queryKey: ['publishers', viewerId],
    queryFn: () => api.publishers(session?.token),
  })
  return (
    <AppShell>
      <main className="mx-auto max-w-[1200px] px-5 py-8 sm:px-8 lg:py-10">
        <div className="grid gap-8 md:grid-cols-[300px_minmax(0,1fr)] md:gap-12">
          <ProfileList followedCount={publishers.data?.filter((publisher) => publisher.is_followed).length ?? 0} />
          <section className="min-w-0">
            <Routes>
              <Route index element={<Navigate to="publishers" replace />} />
              <Route path="publishers" element={<FollowedPublishersPanel publishers={publishers.data} loading={publishers.isLoading} failed={publishers.isError} onRetry={() => void publishers.refetch()} />} />
              <Route path="appearance" element={<AppearancePanel />} />
              <Route path="privacy" element={<PrivacyPanel />} />
              <Route path="auth-methods" element={<SignedIn><AuthMethodsPanel /></SignedIn>} />
              <Route path="delete" element={<SignedIn><AccountDeletionPanel /></SignedIn>} />
              <Route path="*" element={<Navigate to="/me" replace />} />
            </Routes>
          </section>
        </div>
      </main>
    </AppShell>
  )
}

function SignedIn({ children }: { children: ReactNode }) {
  const { session } = useAuth()
  return session ? children : <Navigate to="/login" replace state={{ from: '/me' }} />
}

function ProfileList({ followedCount }: { followedCount: number }) {
  const { session, logout } = useAuth()
  const preferences = usePreferences()
  const navigate = useNavigate()
  const username = session?.user.username
  const chosenName = username && !username.toLowerCase().startsWith('reader_') ? username : null
  const accountName = !session ? 'FrameLESS 게스트' : chosenName ?? '내 계정'
  const accountDetail = session?.user.email || null

  return (
    <aside className="min-w-0 md:sticky md:top-24 md:self-start">
      <h1 className="text-[25px] font-extrabold md:text-[22px] md:font-bold">MY</h1>
      <div className="mt-5 flex items-center gap-3.5 border-b border-[var(--line)] pb-5">
        <span className="grid size-[41px] shrink-0 place-items-center rounded-full bg-[var(--inset)]">
          {chosenName
            ? <span className="text-lg font-bold">{chosenName.slice(0, 1).toUpperCase()}</span>
            : <UserRound size={23} className="text-[var(--muted)]" aria-hidden />}
        </span>
        <div className="min-w-0 flex-1">
          <p className="truncate text-base font-semibold">{accountName}</p>
          {(!session || accountDetail) && (
            <p className="mt-1 truncate text-xs leading-[18px] text-[var(--muted)]">
              {accountDetail ?? '로그인하면 구독과 저장 목록을 동기화할 수 있어요.'}
            </p>
          )}
        </div>
      </div>

      <SectionLabel>계정</SectionLabel>
      <NavRow to="/me/privacy" title="개인정보 처리 안내" />
      {session
        ? <NavRow to="/me/auth-methods" title="로그인 방법" />
        : <Link to="/login" state={{ from: '/me' }} className={rowClass}><RowText title="로그인 또는 회원가입" /><Chevron /></Link>}

      <SectionLabel>뉴스 설정</SectionLabel>
      <NavRow to="/me/publishers" title="구독한 언론사 관리" value={session ? `${followedCount}곳` : '로그인 필요'} />
      <button
        type="button"
        role="switch"
        aria-checked={preferences.analysisDefault}
        onClick={() => setPreferences({ analysisDefault: !preferences.analysisDefault })}
        className={rowClass}
      >
        <RowText title="기본 분석 표시" detail="기사를 열 때 하이라이트와 주석 표시" />
        <span className={cn('ml-3 text-xs max-md:hidden', preferences.analysisDefault ? 'text-[var(--ink-diff)]' : 'text-[var(--muted)]')}>
          {preferences.analysisDefault ? '켜짐' : '꺼짐'}
        </span>
        <span aria-hidden className={cn('relative ml-2 h-[26px] w-[43px] shrink-0 rounded-full transition-colors md:h-5 md:w-9', preferences.analysisDefault ? 'bg-[var(--ink-diff)]' : 'bg-[var(--line)]')}>
          <span className={cn('absolute top-[3px] size-5 rounded-full bg-[var(--card)] transition-all md:top-0.5 md:size-4', preferences.analysisDefault ? 'left-[20px] md:left-[18px]' : 'left-[3px] md:left-0.5')} />
        </span>
      </button>

      <SectionLabel>앱</SectionLabel>
      <NavRow to="/me/appearance" title="화면 설정" value={THEME_LABEL[preferences.theme]} />
      <button type="button" className={rowClass} onClick={() => { resetTutorials(); navigate('/') }}>
        <RowText title="튜토리얼 다시 보기" /><Chevron />
      </button>
      <a href={problemReportHref()} className={rowClass}>
        <RowText title="문제 신고" detail="앱 버전과 기기 정보를 붙여 메일로 보내요" /><Chevron />
      </a>
      {session && (
        <button type="button" className={cn(rowClass, 'border-b-0')} onClick={() => void logout()}>
          <RowText title="로그아웃" destructive />
        </button>
      )}
    </aside>
  )
}

const rowClass = 'flex min-h-12 w-full items-center rounded-lg border-b border-[var(--line)]/65 px-2 py-2 text-left hover:bg-[var(--inset)]'

function SectionLabel({ children }: { children: ReactNode }) {
  return <p className="px-2 pb-1 pt-[17px] text-[11px] font-semibold text-[var(--muted)]">{children}</p>
}

function RowText({ title, detail, destructive }: { title: string; detail?: string; destructive?: boolean }) {
  return (
    <span className="min-w-0 flex-1">
      <span className={cn('block text-sm font-medium', destructive ? 'text-[var(--danger)]' : 'text-[var(--ink)]')}>{title}</span>
      {detail && <span className="mt-1 block text-[11px] text-[var(--muted)]">{detail}</span>}
    </span>
  )
}

function Chevron() {
  return <ChevronRight size={15} className="shrink-0 text-[var(--muted)]" aria-hidden />
}

function NavRow({ to, title, value }: { to: string; title: string; value?: string }) {
  return (
    <NavLink to={to} className={({ isActive }) => cn(rowClass, isActive && 'bg-[var(--inset)]')}>
      <RowText title={title} />
      {value && <span className="ml-3 mr-1 text-xs text-[var(--muted)]">{value}</span>}
      <Chevron />
    </NavLink>
  )
}

function PanelHeader({ title, subtitle }: { title: string; subtitle: string }) {
  return (
    <header className="mb-5">
      <h2 className="text-[19px] font-bold">{title}</h2>
      <p className="mt-1.5 text-xs leading-[18px] text-[var(--muted)]">{subtitle}</p>
    </header>
  )
}

function koreanError(error: unknown) {
  const code = error instanceof ApiError ? error.code : undefined
  switch (code) {
    case 'REAUTH_REQUIRED': return '본인 확인을 다시 진행해 주세요.'
    case 'INVALID_PROOF': return '인증번호가 올바르지 않거나 만료됐어요. 다시 확인해 주세요.'
    case 'RATE_LIMITED': return '요청이 많아요. 잠시 후 다시 시도해 주세요.'
    case 'MAIL_UNAVAILABLE': return '인증메일을 보내지 못했어요. 잠시 후 다시 시도해 주세요.'
    case 'AUTH_REQUIRED': return '로그인이 만료됐어요. 다시 로그인해 주세요.'
    default: return '요청을 처리하지 못했어요. 다시 시도해 주세요.'
  }
}

/* ---------- 구독 관리 (PortalFollowedPublishersScreen) ---------- */

type PublisherFilter = 'ALL' | 'SUBSCRIBED'

function normalizedName(publisher: Publisher) {
  return publisher.name.normalize('NFKC').trim().toLowerCase()
}

function byName(a: Publisher, b: Publisher) {
  const latin = (publisher: Publisher) => {
    const first = normalizedName(publisher).charAt(0)
    return !((first >= '가' && first <= '힣') || (first >= 'ㄱ' && first <= 'ㅣ'))
  }
  const compare = (x: string, y: string) => (x < y ? -1 : x > y ? 1 : 0)
  return Number(latin(a)) - Number(latin(b)) || compare(normalizedName(a), normalizedName(b)) || compare(a.code, b.code)
}

/** android PublisherOrdering: 전체 in 가나다순, 구독 in the order they were followed. */
function orderedPublishers(publishers: Publisher[], filter: PublisherFilter) {
  if (filter === 'ALL') return [...publishers].sort(byName)
  return publishers.filter((publisher) => publisher.is_followed)
    .sort((a, b) => (a.follow_order ?? Number.MAX_SAFE_INTEGER) - (b.follow_order ?? Number.MAX_SAFE_INTEGER) || byName(a, b))
}

function FollowedPublishersPanel({ publishers = [], loading, failed, onRetry }: {
  publishers?: Publisher[]
  loading: boolean
  failed: boolean
  onRetry: () => void
}) {
  const { session } = useAuth()
  const viewerId = session?.user.id ?? 'guest'
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [filter, setFilter] = useState<PublisherFilter>('ALL')
  const [query, setQuery] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const visible = useMemo(() => orderedPublishers(publishers, filter), [publishers, filter])
  const needle = query.trim().toLowerCase()
  const matches = visible.filter((publisher) => publisher.name.toLowerCase().includes(needle))

  const follow = useMutation({
    mutationFn: ({ code, followed }: { code: string; followed: boolean }) => {
      const current = orderedPublishers(publishers, 'SUBSCRIBED').map((publisher) => publisher.code)
      const next = followed ? [...current.filter((item) => item !== code), code] : current.filter((item) => item !== code)
      return api.replaceFollowedPublishers(session!.token, next)
    },
    onMutate: ({ code }) => setErrors((current) => {
      const next = { ...current }
      delete next[code]
      return next
    }),
    onSuccess: async (codes) => {
      const order = new Map(codes.map((code, index) => [code, index]))
      queryClient.setQueryData<Publisher[]>(['publishers', viewerId], (current = []) => current.map((publisher) => ({
        ...publisher,
        is_followed: order.has(publisher.code),
        follow_order: order.get(publisher.code) ?? null,
      })))
      await queryClient.invalidateQueries({ queryKey: ['stories', viewerId] })
    },
    onError: (_error, { code }) => setErrors((current) => ({ ...current, [code]: '언론사 설정을 저장하지 못했어요.' })),
  })
  const pendingCode = follow.isPending ? follow.variables?.code : undefined

  function toggle(publisher: Publisher) {
    if (!session) {
      navigate('/login', { state: { from: '/me/publishers' } })
      return
    }
    follow.mutate({ code: publisher.code, followed: !publisher.is_followed })
  }

  return (
    <div>
      <PanelHeader
        title="구독 관리"
        subtitle={session ? '관심 언론사를 구독하거나 해지할 수 있어요.' : '로그인하면 구독 설정을 저장할 수 있어요.'}
      />
      <div className="flex items-center justify-between gap-3">
        <div role="tablist" aria-label="언론사 목록" className="flex h-12 w-[176px] rounded-xl bg-[var(--inset)] p-1">
          {(['ALL', 'SUBSCRIBED'] as const).map((option) => (
            <button
              key={option}
              type="button"
              role="tab"
              aria-selected={filter === option}
              onClick={() => setFilter(option)}
              className={cn('flex-1 rounded-[9px] text-sm', filter === option ? 'bg-[var(--card)] font-semibold text-[var(--ink)]' : 'font-medium text-[var(--muted)]')}
            >{option === 'ALL' ? '전체' : '구독'}</button>
          ))}
        </div>
        <span className="text-xs text-[var(--muted)]">{filter === 'ALL' ? '가나다순' : '구독한 순서'}</span>
      </div>
      <div className="mt-3 flex h-12 items-center rounded-[14px] bg-[var(--inset)] pl-3.5">
        <Search size={18} className="shrink-0 text-[var(--muted)]" aria-hidden />
        <input
          value={query}
          onChange={(event) => setQuery(event.target.value)}
          placeholder="언론사 검색"
          aria-label="언론사 검색"
          className="ml-2.5 h-full min-w-0 flex-1 bg-transparent text-sm text-[var(--ink)] outline-none placeholder:text-[var(--muted)]"
        />
        {query && (
          <button type="button" aria-label="언론사 검색어 지우기" onClick={() => setQuery('')} className="grid size-12 place-items-center text-[var(--muted)]">
            <X size={18} />
          </button>
        )}
      </div>

      <div className="mt-2">
        {loading ? (
          <p className="flex items-center gap-2 py-10 text-sm text-[var(--muted)]"><LoaderCircle className="animate-spin" size={16} /> 언론사를 불러오는 중이에요…</p>
        ) : failed ? (
          <div className="py-10 text-center text-sm">
            <p className="text-[var(--muted)]">언론사를 불러오지 못했어요.</p>
            <button type="button" onClick={onRetry} className="mt-2 font-semibold hover:underline">다시 시도</button>
          </div>
        ) : publishers.length === 0 ? (
          <EmptyMessage title="표시할 언론사가 없어요" />
        ) : filter === 'SUBSCRIBED' && visible.length === 0 ? (
          <EmptyMessage title="아직 구독한 언론사가 없어요" detail="관심 있는 언론사를 구독해 보세요" action="전체 언론사 보기" onAction={() => setFilter('ALL')} />
        ) : matches.length === 0 ? (
          <EmptyMessage title="일치하는 언론사가 없어요" />
        ) : (
          <ul>
            {matches.map((publisher) => {
              const followed = Boolean(publisher.is_followed)
              const pending = pendingCode === publisher.code
              return (
                <li key={publisher.code} className="border-b border-[var(--line)]/60 last:border-b-0">
                  <div className="flex items-center gap-3.5 py-3">
                    <PublisherLogo publisher={publisher} size={36} />
                    <span className="min-w-0 flex-1 truncate text-[15px] font-semibold">{publisher.name}</span>
                    <button
                      type="button"
                      disabled={follow.isPending}
                      onClick={() => toggle(publisher)}
                      aria-label={`${publisher.name} ${followed ? '구독 취소' : '구독'}`}
                      aria-pressed={followed}
                      className={cn('inline-flex h-10 min-w-[92px] items-center justify-center gap-1.5 rounded-lg px-2 text-[13px] font-medium hover:bg-[var(--inset)] disabled:hover:bg-transparent',
                        followed || pending ? 'text-[var(--muted)]' : 'text-[var(--ink)]')}
                    >
                      {pending ? <LoaderCircle size={15} className="animate-spin" /> : followed ? <Check size={15} /> : <Plus size={15} />}
                      {followed ? '구독 중' : '구독'}
                    </button>
                  </div>
                  {errors[publisher.code] && <p role="alert" className="pb-3 pl-[50px] text-xs text-[var(--danger)]">{errors[publisher.code]}</p>}
                </li>
              )
            })}
          </ul>
        )}
      </div>
    </div>
  )
}

function EmptyMessage({ title, detail, action, onAction }: { title: string; detail?: string; action?: string; onAction?: () => void }) {
  return (
    <div className="py-14 text-center">
      <p className="text-sm font-semibold">{title}</p>
      {detail && <p className="mt-1.5 text-xs text-[var(--muted)]">{detail}</p>}
      {action && (
        <button type="button" onClick={onAction} className="mt-4 h-10 rounded-xl bg-[var(--accent)] px-4 text-[13px] font-semibold text-[var(--on-accent)]">{action}</button>
      )}
    </div>
  )
}

/* ---------- 화면 설정 (PortalAppearanceSettingsScreen) ---------- */

const THEME_OPTIONS: { value: ThemePreference; title: string; detail: string }[] = [
  { value: 'system', title: '기기 설정 사용', detail: '휴대폰의 라이트·다크 모드 설정을 따라요.' },
  { value: 'light', title: '라이트 모드', detail: '항상 밝은 화면으로 표시해요.' },
  { value: 'dark', title: '다크 모드', detail: '항상 차분한 어두운 화면으로 표시해요.' },
]

function AppearancePanel() {
  const { theme } = usePreferences()
  return (
    <div>
      <PanelHeader title="화면 설정" subtitle="읽기 환경에 맞는 화면 모드를 선택하세요." />
      <div role="radiogroup" aria-label="화면 모드">
        {THEME_OPTIONS.map((option) => {
          const selected = theme === option.value
          return (
            <button
              key={option.value}
              type="button"
              role="radio"
              aria-checked={selected}
              onClick={() => setPreferences({ theme: option.value })}
              className="flex w-full items-center gap-4 border-b border-[var(--line)] py-[15px] text-left last:border-b-0"
            >
              <span className="min-w-0 flex-1">
                <span className="block text-[15px] font-bold">{option.title}</span>
                <span className="mt-1 block text-[11.5px] leading-[17px] text-[var(--muted)]">{option.detail}</span>
              </span>
              <span className={cn('grid size-[22px] shrink-0 place-items-center rounded-full border-[1.5px]', selected ? 'border-[var(--accent)]' : 'border-[var(--muted)]')}>
                {selected && <span className="size-3 rounded-full bg-[var(--accent)]" />}
              </span>
            </button>
          )
        })}
      </div>
    </div>
  )
}

/* ---------- 개인정보 처리 안내 (PrivacyInfoScreen) ---------- */

const PRIVACY_SECTIONS = [
  ['계정과 이용 기록', '이메일과 계정 식별자, 저장·구독·반응 및 최근 열람 기록을 서비스 제공에 사용해요. 비밀번호는 해시로 보관하며, 소셜 로그인 제공자의 비밀번호는 받지 않아요.'],
  ['서비스 진단', 'Firebase를 통해 앱 이용 이벤트, 오류와 성능 정보를 확인해요. 인증번호·비밀번호·로그인 토큰은 진단 이벤트에 넣지 않아요.'],
  ['보관과 삭제', '회원 탈퇴 시 계정과 연결된 개인 이용 기록을 삭제해요. 보안용 요청 제한 기록은 단기 만료되며, 백업과 외부 진단 서비스의 기록은 별도 보관 정책이 적용돼요. 공개 기사와 분석은 계정 삭제 대상이 아니에요.'],
  ['문의', `개인정보 확인·삭제 문의: ${PRIVACY_CONTACT}`],
] as const

function PrivacyPanel() {
  return (
    <div className="max-w-[640px]">
      <OwnershipHeading title="개인정보 처리 안내" description="FrameLESS의 계정 정보와 이용 기록 처리 안내예요." />
      {PRIVACY_SECTIONS.map(([title, body]) => (
        <section key={title}>
          <h3 className="mb-[7px] mt-5 text-sm font-semibold">{title}</h3>
          <p className="text-[13px] leading-[23px] text-[var(--muted)]">{body}</p>
        </section>
      ))}
    </div>
  )
}

function OwnershipHeading({ title, description }: { title: string; description: string }) {
  return (
    <header className="mb-7">
      <h2 className="font-serif text-[28px] font-bold leading-[37px]">{title}</h2>
      <p className="mt-2.5 text-sm leading-[22px] text-[var(--muted)]">{description}</p>
    </header>
  )
}

function Message({ error, notice }: { error?: string | null; notice?: string | null }) {
  const message = error ?? notice
  if (!message) return null
  return (
    <p role={error ? 'alert' : 'status'} className={cn('mt-3 text-[13px] leading-5', error ? 'text-[var(--danger)]' : 'text-[var(--ink2)]')}>
      {message}
    </p>
  )
}

const fieldClass = 'h-12 w-full rounded-[13px] border border-[var(--line)] bg-[var(--card)] px-4 text-[15px] text-[var(--ink)] outline-none placeholder:text-[var(--muted)] focus:border-[var(--ink)]'
const primaryButtonClass = 'inline-flex h-[52px] w-full items-center justify-center rounded-[13px] bg-[var(--accent)] text-sm font-semibold text-[var(--on-accent)] disabled:opacity-50'

function useAuthMethods() {
  const { session } = useAuth()
  return useQuery({
    queryKey: ['auth-methods', session?.user.id],
    queryFn: () => api.authMethods(session!.token),
    enabled: Boolean(session),
    retry: false,
  })
}

/* ---------- 로그인 방법 (AuthMethodsScreen) ---------- */

const PROVIDER_LABEL: Record<string, string> = { GOOGLE: 'Google', KAKAO: '카카오' }

function AuthMethodsPanel() {
  const { session } = useAuth()
  const queryClient = useQueryClient()
  const methodsQuery = useAuthMethods()
  const methods = methodsQuery.data
  const [challenge, setChallenge] = useState<EmailChallenge | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)
  const [resendUntil, setResendUntil] = useState(0)

  async function sendCode() {
    if (busy) return
    setBusy(true); setError(null); setNotice(null)
    try {
      const next = await api.startEmailVerification(session!.token)
      setChallenge(next)
      setResendUntil(Date.now() + Math.min(3600, Math.max(1, next.retry_after)) * 1000)
    } catch (failure) {
      if (failure instanceof ApiError && failure.retryAfterSeconds) setResendUntil(Date.now() + failure.retryAfterSeconds * 1000)
      setError(koreanError(failure))
    } finally { setBusy(false) }
  }

  async function confirm(code: string) {
    if (busy || !challenge) return
    if (!/^\d{6}$/.test(code)) { setError('6자리 인증번호를 입력해 주세요.'); return }
    setBusy(true); setError(null)
    try {
      const next = await api.verifyEmail(session!.token, { challenge_id: challenge.challenge_id, verification_code: code })
      queryClient.setQueryData<AuthMethods>(['auth-methods', session!.user.id], next)
      setChallenge(null)
      setNotice('이메일 인증을 완료했어요.')
    } catch (failure) {
      setError(koreanError(failure))
    } finally { setBusy(false) }
  }

  if (challenge && methods?.email) {
    return (
      <EmailCodeForm
        email={methods.email}
        busy={busy}
        error={error}
        resendUntil={resendUntil}
        onSubmit={(code) => void confirm(code)}
        onResend={() => void sendCode()}
        onBack={() => { setChallenge(null); setError(null) }}
      />
    )
  }

  return (
    <div className="max-w-[480px]">
      <OwnershipHeading title="로그인 방법" description="지금 계정에 로그인 방법을 연결해 이어서 사용하세요." />
      {!methods ? (
        methodsQuery.isLoading
          ? <LoaderCircle className="animate-spin text-[var(--muted)]" size={24} aria-label="불러오는 중" />
          : <button type="button" onClick={() => void methodsQuery.refetch()} className="text-sm font-semibold hover:underline">다시 불러오기</button>
      ) : (
        <>
          <p className="text-xs font-medium text-[var(--muted)]">이메일</p>
          <p className="mt-2 text-base font-semibold leading-6">{methods.email ?? '소셜 계정으로 로그인 중'}</p>
          {methods.email && (
            <div className="mt-2 flex items-center">
              <span className="flex-1 text-xs text-[var(--muted)]">{methods.email_verified ? '인증된 이메일' : '기존 계정 · 이메일 미인증'}</span>
              {!methods.email_verified && (
                <button type="button" disabled={busy} onClick={() => void sendCode()} className="h-10 px-2 text-[13px] font-semibold hover:underline disabled:opacity-50">인증하기</button>
              )}
            </div>
          )}
          {methods.providers.length > 0 && (
            <>
              <Divider label="소셜 계정 연결" />
              <ul className="flex flex-col gap-2.5">
                {[...methods.providers].sort().map((provider) => (
                  <li key={provider} className="flex min-h-[52px] items-center rounded-[13px] border border-[var(--line)] px-[18px] text-sm font-medium text-[var(--muted)]">
                    <span className="flex-1 text-center">{PROVIDER_LABEL[provider] ?? provider} 연결됨</span>
                    <Check size={18} aria-hidden />
                  </li>
                ))}
              </ul>
              <p className="mt-4 text-xs leading-[19px] text-[var(--muted)]">연결해도 저장한 기사와 구독 목록은 그대로 유지돼요.</p>
            </>
          )}
        </>
      )}
      <Message error={error ?? (methodsQuery.isError ? koreanError(methodsQuery.error) : null)} notice={notice} />
      {methods && (
        <Link to="/me/delete" className="mt-7 inline-flex h-10 items-center text-xs text-[var(--muted)] hover:text-[var(--ink)]">회원 탈퇴</Link>
      )}
    </div>
  )
}

function Divider({ label }: { label: string }) {
  return (
    <div className="flex items-center gap-3.5 py-[22px]">
      <span className="h-px flex-1 bg-[var(--line)]" />
      <span className="text-[11px] text-[var(--muted)]">{label}</span>
      <span className="h-px flex-1 bg-[var(--line)]" />
    </div>
  )
}

function EmailCodeForm({ email, busy, error, resendUntil, onSubmit, onResend, onBack }: {
  email: string
  busy: boolean
  error: string | null
  resendUntil: number
  onSubmit: (code: string) => void
  onResend: () => void
  onBack: () => void
}) {
  const [code, setCode] = useState('')
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    if (resendUntil <= Date.now()) return
    const timer = window.setInterval(() => setNow(Date.now()), 1000)
    return () => window.clearInterval(timer)
  }, [resendUntil])
  const resendSeconds = Math.max(0, Math.ceil((resendUntil - now) / 1000))

  function submit(event: FormEvent) {
    event.preventDefault()
    onSubmit(code)
  }

  return (
    <form className="max-w-[480px]" onSubmit={submit}>
      <OwnershipHeading title="이메일을 확인해 주세요" description="아래 주소로 보낸 인증번호 6자리를 입력해 주세요." />
      <p className="mb-6 text-base font-semibold leading-6">{email}</p>
      <label className="form-label">인증번호
        <input
          value={code}
          onChange={(event) => setCode(event.target.value.replace(/[^0-9]/g, '').slice(0, 6))}
          inputMode="numeric"
          autoComplete="one-time-code"
          placeholder="6자리 숫자"
          disabled={busy}
          autoFocus
          className={cn(fieldClass, 'text-2xl font-medium tracking-[0.3em] placeholder:text-[15px] placeholder:tracking-normal')}
        />
      </label>
      <p className="mt-2.5 text-xs leading-[19px] text-[var(--muted)]">인증번호는 10분 동안 사용할 수 있어요.</p>
      <Message error={error} />
      <button type="submit" disabled={busy} className={cn(primaryButtonClass, 'mt-[26px]')}>{busy ? '확인하는 중…' : '인증 완료'}</button>
      <div className="mt-3 flex justify-center gap-4 text-[13px]">
        <button type="button" disabled={busy} onClick={onBack} className="h-10 text-[var(--muted)] hover:text-[var(--ink)]">뒤로</button>
        <button type="button" disabled={busy || resendSeconds > 0} onClick={onResend} className="h-10 font-semibold disabled:font-normal disabled:text-[var(--muted)]">
          {resendSeconds > 0 ? `${resendSeconds}초 후 다시 보내기` : '인증번호 다시 보내기'}
        </button>
      </div>
      <p className="text-center text-xs leading-[19px] text-[var(--muted)]">메일이 보이지 않으면 스팸함도 확인해 주세요.</p>
    </form>
  )
}

/* ---------- 회원 탈퇴 (AccountDeletionScreen) ---------- */

function AccountDeletionPanel() {
  const { session, logout } = useAuth()
  const navigate = useNavigate()
  const methodsQuery = useAuthMethods()
  const methods = methodsQuery.data
  const [confirmed, setConfirmed] = useState(false)
  const [password, setPassword] = useState('')
  const [error, setError] = useState<string | null>(null)
  const [busy, setBusy] = useState(false)

  async function submit(event: FormEvent) {
    event.preventDefault()
    if (busy || !confirmed || !password) return
    setBusy(true); setError(null)
    try {
      await api.deleteAccount(session!.token, password)
      setPassword('')
      const done = logout()
      navigate('/', { replace: true })
      await done
    } catch (failure) {
      if (failure instanceof ApiError && failure.code === 'AUTH_REQUIRED') {
        const done = logout()
        navigate('/login', { replace: true, state: { from: '/me' } })
        await done
        return
      }
      setError(koreanError(failure))
      setBusy(false)
    }
  }

  return (
    <form className="max-w-[480px]" onSubmit={(event) => void submit(event)}>
      <OwnershipHeading title="회원 탈퇴" description="계정과 저장한 기사, 구독, 반응 내역이 삭제되며 복구할 수 없어요." />
      <label className="flex items-center gap-3 py-3 text-[13px] leading-[21px]">
        <input
          type="checkbox"
          checked={confirmed}
          disabled={busy}
          onChange={(event) => setConfirmed(event.target.checked)}
          className="size-[18px] shrink-0 accent-[var(--danger)]"
        />
        안내를 확인했으며 계정을 삭제할게요.
      </label>
      {methodsQuery.isLoading && <LoaderCircle className="mt-3 animate-spin text-[var(--muted)]" size={20} aria-label="불러오는 중" />}
      {methods?.has_password && (
        <>
          <label className="form-label mt-3">현재 비밀번호
            <input type="password" value={password} onChange={(event) => setPassword(event.target.value)}
              autoComplete="current-password" disabled={busy} className={fieldClass} />
          </label>
          <button type="submit" disabled={busy || !confirmed || !password}
            className="mt-4 inline-flex h-[52px] w-full items-center justify-center rounded-[13px] bg-[var(--danger)] text-sm font-semibold text-[var(--bg)] disabled:opacity-50">
            {busy ? '처리 중…' : '회원 탈퇴'}
          </button>
        </>
      )}
      {methods && !methods.has_password && (
        <p className="mt-2 text-[13px] leading-[21px] text-[var(--muted)]">
          연결된 로그인 방법을 사용할 수 없어요. {PRIVACY_CONTACT}으로 문의해 주세요.
        </p>
      )}
      <Message error={error ?? (methodsQuery.isError ? koreanError(methodsQuery.error) : null)} />
      <button type="button" disabled={busy} onClick={() => navigate('/me/auth-methods')}
        className="mt-3.5 h-10 w-full text-sm text-[var(--muted)] hover:text-[var(--ink)]">돌아가기</button>
    </form>
  )
}
