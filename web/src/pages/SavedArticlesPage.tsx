import { useInfiniteQuery } from '@tanstack/react-query'
import { Bookmark, LoaderCircle } from 'lucide-react'
import type { ReactNode } from 'react'
import { Link } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { ArticleRow } from '../components/ArticleRow'
import { AppShell } from '../components/AppShell'
import { api, ApiError } from '../lib/api'

/** The app's NewsSavedScreen: 저장한 기사, newest save first. */
export function SavedArticlesPage() {
  const { session } = useAuth()
  const token = session!.token
  const userId = session!.user.id
  const savedQuery = useInfiniteQuery({
    queryKey: ['saved-articles', userId],
    queryFn: ({ pageParam }) => api.savedArticles(token, pageParam),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.next_cursor ?? undefined,
  })
  const articles = savedQuery.data?.pages.flatMap((page) => page.items) ?? []
  const errorDetail = savedQuery.error instanceof ApiError ? savedQuery.error.message : '잠시 후 다시 시도해 주세요.'

  return (
    <AppShell>
      <main className="mx-auto w-full max-w-[760px] px-5 sm:px-8">
        <header className="flex items-center gap-2 border-b border-[var(--line)] py-3.5 md:py-[18px]">
          <Bookmark size={19} fill="currentColor" className="text-[var(--accent)] max-md:hidden" aria-hidden />
          <h1 className="text-[25px] font-extrabold md:text-lg md:font-bold">저장한 기사</h1>
        </header>

        {savedQuery.isLoading && <LoadingList />}

        {savedQuery.isError && articles.length === 0 && (
          <SavedMessage title="저장한 기사를 불러오지 못했어요" detail={errorDetail}>
            <ActionButton onClick={() => void savedQuery.refetch()}>다시 시도</ActionButton>
          </SavedMessage>
        )}

        {!savedQuery.isLoading && !savedQuery.isError && articles.length === 0 && (
          <SavedMessage title="아직 저장한 기사가 없어요" detail="기사의 북마크 버튼을 누르면 이곳에서 다시 읽을 수 있어요.">
            <Link to="/" className="mt-1 rounded-full border border-[var(--line)] px-4 py-2.5 text-[13px] font-medium hover:bg-[var(--inset)]">
              기사 둘러보기
            </Link>
          </SavedMessage>
        )}

        {articles.length > 0 && (
          <section aria-label="저장한 기사 목록" className="pb-6">
            {articles.map((article, index) => (
              <div key={article.id}>
                {index > 0 && <hr className="border-[var(--line)]" />}
                <ArticleRow article={article} />
              </div>
            ))}
            {savedQuery.isFetchNextPageError ? (
              <SavedMessage title="다음 기사를 불러오지 못했어요" detail="잠시 후 다시 시도해 주세요.">
                <ActionButton onClick={() => void savedQuery.fetchNextPage()}>다시 시도</ActionButton>
              </SavedMessage>
            ) : savedQuery.hasNextPage && (
              <button
                type="button"
                disabled={savedQuery.isFetchingNextPage}
                onClick={() => void savedQuery.fetchNextPage()}
                className="mt-2 flex w-full items-center justify-center gap-2 rounded-xl py-4 text-[13px] font-semibold text-[var(--accent)] hover:bg-[var(--inset)] disabled:text-[var(--muted)]"
              >
                {savedQuery.isFetchingNextPage ? <><LoaderCircle className="animate-spin" size={15} /> 불러오는 중…</> : '기사 더 보기'}
              </button>
            )}
          </section>
        )}
      </main>
    </AppShell>
  )
}

function SavedMessage({ title, detail, children }: { title: string; detail: string; children: ReactNode }) {
  return (
    <div className="flex flex-col items-center gap-2.5 px-8 py-20 text-center">
      <p className="font-semibold">{title}</p>
      <p className="text-[13px] leading-5 text-[var(--muted)]">{detail}</p>
      {children}
    </div>
  )
}

function ActionButton({ onClick, children }: { onClick: () => void; children: ReactNode }) {
  return (
    <button type="button" onClick={onClick}
      className="mt-1 rounded-full border border-[var(--line)] px-4 py-2.5 text-[13px] font-medium hover:bg-[var(--inset)]">
      {children}
    </button>
  )
}

function LoadingList() {
  return (
    <div className="grid gap-3.5 py-5" aria-label="불러오는 중" role="status">
      {[0, 1, 2, 3].map((i) => (
        <div key={i} className="rounded-[10px] bg-[var(--inset)] p-4">
          <div className="h-5 rounded-md bg-[var(--line)]" />
          <div className="mt-2 h-5 w-3/4 rounded-md bg-[var(--line)]" />
          <div className="mt-3 h-2.5 w-1/4 rounded-full bg-[var(--line)]" />
        </div>
      ))}
    </div>
  )
}
