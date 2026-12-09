import { LogIn, LogOut, Menu, UserRound, X } from 'lucide-react'
import { useState, type ReactNode } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { NEWS_CATEGORIES } from '../lib/types'
import { categoryFromParam, categoryLabel } from '../lib/utils'
import { Button } from './ui/Button'

export function AppShell({ children }: { children: ReactNode }) {
  const { session, logout } = useAuth()
  const location = useLocation()
  const activeCategory = categoryFromParam(new URLSearchParams(location.search).get('category'))
  const [menuOpen, setMenuOpen] = useState(false)
  const returnPath = `${location.pathname}${location.search}`

  return (
    <div className="min-h-screen bg-[var(--bg)] text-[var(--ink)]">
      <header className="sticky top-0 z-40 border-b border-[var(--line)] bg-[var(--bg)]/95 backdrop-blur">
        <div className="mx-auto flex h-16 max-w-[1200px] items-center px-5 sm:px-8">
          <Link to="/" className="text-[20px] font-bold tracking-[-0.03em]">
            FrameLESS
          </Link>
          <nav className="ml-10 hidden h-full items-center gap-6 md:flex" aria-label="주요 메뉴">
            {NEWS_CATEGORIES.map((category) => (
              <Link
                key={category}
                to={`/?category=${category}`}
                aria-current={location.pathname === '/' && activeCategory === category ? 'page' : undefined}
                className="nav-link"
              >
                {categoryLabel(category)}
              </Link>
            ))}
            <Link
              to={session ? '/saved' : '/login'}
              state={session ? undefined : { from: returnPath }}
              aria-current={location.pathname === '/saved' ? 'page' : undefined}
              className="nav-link"
            >저장</Link>
          </nav>
          <div className="ml-auto hidden items-center gap-3 text-sm text-[var(--muted)] md:flex">
            {session ? <>
              <UserRound size={16} aria-hidden />
              <span>{session.user.username}</span>
              {session.user.is_developer && <span className="rounded-full bg-[var(--inset)] px-2 py-0.5 text-[11px] font-semibold text-[var(--ink)]">ADMIN</span>}
              <Button variant="ghost" size="small" onClick={() => void logout()}>
                <LogOut size={15} aria-hidden /> 로그아웃
              </Button>
            </> : (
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
              {NEWS_CATEGORIES.map((category) => (
                <Link key={category} to={`/?category=${category}`} onClick={() => setMenuOpen(false)}>{categoryLabel(category)}</Link>
              ))}
              <Link
                to={session ? '/saved' : '/login'}
                state={session ? undefined : { from: returnPath }}
                onClick={() => setMenuOpen(false)}
              >저장</Link>
              {session ? (
                <button className="mt-2 flex items-center gap-2 border-t border-[var(--line)] pt-3 text-left" onClick={() => void logout()}>
                  <LogOut size={15} /> 로그아웃
                </button>
              ) : (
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
