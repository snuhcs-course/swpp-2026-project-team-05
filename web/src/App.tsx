import { LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { Navigate, Route, Routes } from 'react-router-dom'
import { useAuth } from './auth/useAuth'
import { OnboardingGate } from './components/OnboardingDialog'
import { ArticlePage } from './pages/ArticlePage'
import { FeedPage } from './pages/FeedPage'
import { LoginPage } from './pages/LoginPage'
import { MyPage } from './pages/MyPage'
import { SavedArticlesPage } from './pages/SavedArticlesPage'

function Protected({ children }: { children: ReactNode }) {
  const { session, loading } = useAuth()
  if (loading) {
    return <div className="flex min-h-screen items-center justify-center gap-2 bg-[var(--paper)] text-sm text-[var(--muted)]"><LoaderCircle className="animate-spin" size={18} /> 로그인 정보를 확인하는 중…</div>
  }
  return session ? children : <Navigate to="/login" replace />
}

export default function App() {
  return (
    <>
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/" element={<FeedPage />} />
      <Route path="/articles/:id" element={<ArticlePage />} />
      <Route path="/saved" element={<Protected><SavedArticlesPage /></Protected>} />
      <Route path="/me/*" element={<MyPage />} />
      <Route path="*" element={<Navigate to="/" replace />} />
    </Routes>
    <OnboardingGate />
    </>
  )
}
