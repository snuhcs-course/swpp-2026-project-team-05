import { ArrowRight } from 'lucide-react'
import { useEffect, useRef, type CSSProperties, type ReactNode } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { setPreferences, usePreferences } from '../lib/preferences'
import { BrandRow } from './AuthForm'

/** The app's OnboardingScreen timeline (ms): the two examples, the comparison note, the copy, then the actions. */
const SECOND_EXAMPLE = 1130
const COMPARISON_NOTE = 2260
const COPY_FIRST = 2860
const COPY_SECOND = 3750
const ACTIONS = 4640

function reducedMotion() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(prefers-reduced-motion: reduce)').matches
}

/**
 * First-visit onboarding (android OnboardingScreen) as a dialog over any page but /login. It shows while
 * `onboardingSeen` is false, so 튜토리얼 다시 보기 and the reading-guide card can replay it at any time.
 */
export function OnboardingGate() {
  const { onboardingSeen } = usePreferences()
  const { pathname } = useLocation()
  if (onboardingSeen || pathname === '/login') return null
  return <OnboardingDialog />
}

function OnboardingDialog() {
  const { session } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const dialog = useRef<HTMLElement>(null)
  const still = reducedMotion()

  const finish = () => setPreferences({ onboardingSeen: true })

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => { if (event.key === 'Escape') setPreferences({ onboardingSeen: true }) }
    window.addEventListener('keydown', onKey)
    const overflow = document.body.style.overflow
    document.body.style.overflow = 'hidden'
    dialog.current?.focus({ preventScroll: true })
    return () => {
      window.removeEventListener('keydown', onKey)
      document.body.style.overflow = overflow
    }
  }, [])

  const enter = (delay: number, duration = 680): CSSProperties | undefined => still ? undefined : {
    animation: `fade-in ${duration}ms cubic-bezier(0.4, 0, 0.2, 1) ${delay}ms both`,
  }

  return (
    <div className="fixed inset-0 z-[60] flex items-center justify-center bg-black/45 p-4 sm:p-6">
      <section
        ref={dialog}
        tabIndex={-1}
        role="dialog"
        aria-modal="true"
        aria-labelledby="onboarding-title"
        className="flex max-h-[calc(100dvh-2rem)] w-full max-w-[480px] flex-col overflow-hidden rounded-2xl bg-[var(--card)] outline-none text-[var(--ink)] shadow-2xl"
      >
        <div className="flex items-center pl-[22px] pr-3 pt-3">
          <BrandRow compact />
          <button type="button" onClick={finish}
            className="ml-auto min-h-12 rounded-lg px-2.5 text-sm text-[var(--muted)] hover:text-[var(--ink)]">건너뛰기</button>
        </div>

        <div className="flex flex-1 flex-col gap-5 overflow-y-auto px-6 py-4">
          <div className="grid gap-2.5">
            <ExampleCard caption="조세일보 · 정치" style={enter(0)}>
              대통령은 개혁 과제를 둘러싼 <Marked>여권 내부의 반발과 이견</Marked>을 비판했다.
            </ExampleCard>
            <p style={enter(COMPARISON_NOTE, 380)}
              className="rounded-[14px] bg-[var(--tint-diff)] px-4 py-2 text-sm leading-[22px] text-[var(--ink-diff)]">
              <strong className="font-semibold">비교 포인트: </strong>
              조세일보는 여권 내부의 이견을, 경기일보는 반발에 ‘편승’한 인물들의 행동을 강조해요.
            </p>
            <ExampleCard caption="경기일보 · 정치" style={enter(SECOND_EXAMPLE)}>
              대통령은 개혁에 따른 <Marked>반발에 편승하는 공인들</Marked>을 향해 경고했다.
            </ExampleCard>
          </div>
          <div id="onboarding-title" className="grid gap-1 text-base leading-6 text-[var(--ink2)]">
            <p style={enter(COPY_FIRST, 700)}>FrameLESS는 같은 사건을 전한 기사들의 표현을 나란히 보여줘요.</p>
            <p style={enter(COPY_SECOND)}>판단은 여러분의 몫이에요.</p>
          </div>
        </div>

        <div className="grid gap-2 px-6 pb-5 pt-4" style={enter(ACTIONS, 390)}>
          <button type="button" onClick={finish}
            className="flex min-h-12 items-center justify-center gap-2 rounded-full bg-[var(--accent)] px-4 text-sm font-semibold text-[var(--on-accent)] hover:opacity-90">
            시작하기 <ArrowRight size={16} aria-hidden />
          </button>
          {!session && (
            <button type="button"
              onClick={() => {
                finish()
                navigate('/login', { state: { from: `${location.pathname}${location.search}` } })
              }}
              className="min-h-12 rounded-full border border-[var(--line)] px-4 text-sm font-medium text-[var(--ink)] hover:bg-[var(--inset)]">
              로그인하러 가기
            </button>
          )}
        </div>
      </section>
    </div>
  )
}

function ExampleCard({ caption, style, children }: { caption: string; style?: CSSProperties; children: ReactNode }) {
  return (
    <div style={style} className="grid gap-2 rounded-2xl border border-[var(--line)] bg-[var(--bg)] px-[18px] py-4">
      <p className="text-xs text-[var(--muted)]">{caption}</p>
      <p className="font-serif text-base leading-[27px] text-[var(--ink)]">{children}</p>
    </div>
  )
}

function Marked({ children }: { children: ReactNode }) {
  return <mark className="bg-[var(--tint-diff)] font-semibold text-inherit underline underline-offset-4">{children}</mark>
}
