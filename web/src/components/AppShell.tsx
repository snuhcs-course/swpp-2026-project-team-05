import { Bookmark, LogIn, Newspaper, UserRound, type LucideIcon } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { cn } from '../lib/utils'

export function AppShell({ children }: { children: ReactNode }) {
  const { session } = useAuth()
  const location = useLocation()
  const returnPath = `${location.pathname}${location.search}`
  const onMy = location.pathname === '/me' || location.pathname.startsWith('/me/')
  // The reader is a full screen in the app, without the bottom tab bar.
  const reading = location.pathname.startsWith('/articles/')
  // The app's tabs: 뉴스 / 저장 / MY.
  const tabs: { label: string; icon: LucideIcon; to: string; state?: { from: string }; current: boolean }[] = [
    { label: '뉴스', icon: Newspaper, to: '/', current: location.pathname === '/' },
    { label: '저장', icon: Bookmark, to: session ? '/saved' : '/login', state: session ? undefined : { from: returnPath }, current: location.pathname === '/saved' },
    { label: 'MY', icon: UserRound, to: '/me', current: onMy },
  ]

  return (
    <div className={cn('min-h-screen bg-[var(--bg)] text-[var(--ink)]', !reading && 'pb-[calc(60px+env(safe-area-inset-bottom))] md:pb-0')}>
      <header className="sticky top-0 z-40 border-b border-[var(--line)] bg-[var(--bg)]/95 backdrop-blur">
        <div className="mx-auto flex h-14 max-w-[1200px] items-center px-5 sm:px-8 md:h-16">
          <Link to="/" className="font-serif text-[18px] font-bold tracking-[-0.4px] md:font-sans md:text-[20px] md:tracking-[-0.03em]">
            FrameLESS
          </Link>
          <nav className="ml-10 hidden h-full items-center gap-6 md:flex" aria-label="주요 메뉴">
            {tabs.map((tab) => (
              <Link key={tab.label} to={tab.to} state={tab.state} aria-current={tab.current ? 'page' : undefined} className="nav-link">{tab.label}</Link>
            ))}
          </nav>
          <div className="ml-auto flex items-center gap-3 text-sm text-[var(--muted)]">
            {session ? (
              <Link to="/me" className="hidden items-center gap-2 hover:text-[var(--ink)] md:inline-flex">
                <UserRound size={16} aria-hidden />
                <span>{session.user.username}</span>
                {session.user.is_developer && <span className="rounded-full bg-[var(--inset)] px-2 py-0.5 text-[11px] font-semibold text-[var(--ink)]">ADMIN</span>}
              </Link>
            ) : (
              <Link
                to="/login"
                state={{ from: returnPath }}
                className="inline-flex h-9 items-center justify-center gap-2 px-1 text-sm font-medium text-[var(--muted)] hover:text-[var(--ink)] md:px-3"
              ><LogIn size={15} aria-hidden /> 로그인</Link>
            )}
          </div>
        </div>
      </header>
      {children}
      <footer className="mt-16 hidden border-t border-[var(--line)] px-5 py-6 sm:px-8 md:block">
        <div className="mx-auto max-w-[1200px] text-xs text-[var(--muted)]">© 2026 FrameLESS</div>
      </footer>
      {!reading && (
        // android PortalBottomBar: icon over an 11sp label, ink when selected.
        <nav
          className="fixed inset-x-0 bottom-0 z-40 border-t border-[var(--line)]/65 bg-[var(--card)] pb-[env(safe-area-inset-bottom)] md:hidden"
          aria-label="하단 메뉴"
        >
          <div className="flex h-[60px] px-2.5">
            {tabs.map(({ label, icon: Icon, to, state, current }) => (
              <Link
                key={label}
                to={to}
                state={state}
                aria-current={current ? 'page' : undefined}
                className={cn(
                  'flex flex-1 flex-col items-center justify-center gap-[3px] text-[11px] leading-[14px]',
                  current ? 'font-semibold text-[var(--ink)]' : 'font-medium text-[var(--muted)]',
                )}
              >
                <Icon size={22} strokeWidth={current ? 2.2 : 1.8} aria-hidden />
                {label}
              </Link>
            ))}
          </div>
        </nav>
      )}
    </div>
  )
}
