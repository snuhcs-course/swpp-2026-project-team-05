import { LogIn, Menu, UserRound, X } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'

export function AppShell({ children }: { children: ReactNode }) {
  const { session } = useAuth()
  const location = useLocation()
  const [menuOpen, setMenuOpen] = useState(false)
  const returnPath = `${location.pathname}${location.search}`
  const onMy = location.pathname === '/me' || location.pathname.startsWith('/me/')
  // The app's tabs: 뉴스 / 저장 / MY.
  const tabs = [
    { label: '뉴스', to: '/', state: undefined, current: location.pathname === '/' },
    { label: '저장', to: session ? '/saved' : '/login', state: session ? undefined : { from: returnPath }, current: location.pathname === '/saved' },
    { label: 'MY', to: '/me', state: undefined, current: onMy },
  ]

  return (
    <div className="min-h-screen bg-[var(--bg)] text-[var(--ink)]">
      <header className="sticky top-0 z-40 border-b border-[var(--line)] bg-[var(--bg)]/95 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-[1200px] items-center px-5 sm:px-8">
          <Link to="/" className="text-[20px] font-bold tracking-[-0.03em]">
            FrameLESS
          </Link>
          <nav className="ml-10 hidden h-full items-center gap-6 md:flex" aria-label="주요 메뉴">
            {tabs.map((tab) => (
              <Link key={tab.label} to={tab.to} state={tab.state} aria-current={tab.current ? 'page' : undefined} className="nav-link">{tab.label}</Link>
            ))}
          </nav>
          <div className="ml-auto hidden items-center gap-3 text-sm text-[var(--muted)] md:flex">
            {session ? (
              <Link to="/me" className="inline-flex items-center gap-2 hover:text-[var(--ink)]">
                <UserRound size={16} aria-hidden />
                <span>{session.user.username}</span>
                {session.user.is_developer && <span className="rounded-full bg-[var(--inset)] px-2 py-0.5 text-[11px] font-semibold text-[var(--ink)]">ADMIN</span>}
              </Link>
            ) : (
              <Link
                to="/login"
                state={{ from: returnPath }}
                className="inline-flex h-9 items-center justify-center gap-2 px-3 text-sm font-medium text-[var(--muted)] hover:text-[var(--ink)]"
              ><LogIn size={15} aria-hidden /> 로그인</Link>
            )}
          </div>
          <button
            className="ml-auto grid size-10 place-items-center md:hidden"
            onClick={() => setMenuOpen((open) => !open)}
            aria-label="메뉴 열기"
            aria-expanded={menuOpen}
          >
            {menuOpen ? <X /> : <Menu />}
          </button>
        </div>
        {menuOpen && (
          <div className="border-t border-[var(--line)] px-5 py-4 md:hidden">
            <div className="flex flex-col gap-3 text-sm font-semibold">
              {tabs.map((tab) => (
                <Link key={tab.label} to={tab.to} state={tab.state} aria-current={tab.current ? 'page' : undefined} onClick={() => setMenuOpen(false)}>{tab.label}</Link>
              ))}
              {!session && (
                <Link className="mt-2 flex items-center gap-2 border-t border-[var(--line)] pt-3" to="/login" state={{ from: returnPath }} onClick={() => setMenuOpen(false)}>
                  <LogIn size={15} /> 로그인
                </Link>
              )}
            </div>
          </div>
        )}
      </header>
      {children}
      <footer className="mt-16 border-t border-[var(--line)] px-5 py-6 sm:px-8">
        <div className="mx-auto max-w-[1200px] text-xs text-[var(--muted)]">© 2026 FrameLESS</div>
      </footer>
    </div>
  )
}
