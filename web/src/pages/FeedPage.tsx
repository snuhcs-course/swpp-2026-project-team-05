import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { LoaderCircle, Search, X } from 'lucide-react'
import { type FormEvent, type ReactNode, useEffect, useMemo, useState } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { AppShell } from '../components/AppShell'
import { BriefingRail } from '../components/BriefingRail'
import { HomeHighlightLines, ReadingGuideCard, SubscribedPublishers } from '../components/FeedHomePieces'
import { ManageSourcesDialog } from '../components/ManageSourcesDialog'
import { PublisherArticlesPage, PublisherDirectory, type SubscriptionControls } from '../components/PublisherDirectory'
import { api } from '../lib/api'
import { feedBlocks, hasThumbnail } from '../lib/feedBlocks'
import { articleRouteState } from '../lib/navigation'
import { resetTutorials, usePreferences } from '../lib/preferences'
import { orderedPublishers } from '../lib/publishers'
import { NEWS_CATEGORIES, type ArticleSummary, type FeedScope, type NewsCategory, type Publisher, type StorySummary } from '../lib/types'
import { categoryLabel, cn } from '../lib/utils'

type SearchFilter = 'ALL' | NewsCategory

function sectionFromParam(value: string | null): NewsCategory | null {
  return NEWS_CATEGORIES.find((category) => category === value) ?? null
}

/** The news tab (android PortalNewsScreen): 전체 뉴스 / 정치 / 사회 / 경제, each a list of events shown by one article,
 * with the app's search in place of the list while a query is typed. */
export function FeedPage() {
  const { session } = useAuth()
  const token = session?.token
  const viewerId = session?.user.id ?? 'guest'
  const queryClient = useQueryClient()
  const location = useLocation()
  const navigate = useNavigate()
  const [params, setParams] = useSearchParams()
  const publishersTab = params.get('section') === 'publishers'
  const publisherCode = publishersTab ? params.get('publisher') : null
  const section = publishersTab ? null : sectionFromParam(params.get('category'))
  const { readerCoachSeen } = usePreferences()
  const requestedScope = (params.get('scope') === 'following' ? 'FOLLOWING' : 'ALL') as FeedScope
  const scope: FeedScope = session ? requestedScope : 'ALL'
  const [queryInput, setQueryInput] = useState('')
  const [isComposing, setIsComposing] = useState(false)
  const normalizedInput = queryInput.trim().replace(/\s+/g, ' ')
  const [activeQuery, setActiveQuery] = useState('')
  const [searchFilter, setSearchFilter] = useState<SearchFilter>('ALL')
  const [sourcesOpen, setSourcesOpen] = useState(false)
  const queryPending = !isComposing && normalizedInput.length > 0 && activeQuery !== normalizedInput
  const searching = Boolean(normalizedInput || activeQuery)

  useEffect(() => {
    if (!params.has('q')) return
    const updated = new URLSearchParams(params)
    updated.delete('q')
    setParams(updated, { replace: true })
  }, [params, setParams])

  useEffect(() => {
    if (isComposing || !normalizedInput) return
    const timer = window.setTimeout(() => {
      if (normalizedInput !== activeQuery) setSearchFilter('ALL')
      setActiveQuery(normalizedInput)
    }, 300)
    return () => window.clearTimeout(timer)
  }, [activeQuery, isComposing, normalizedInput])

  const publisherQuery = useQuery({
    queryKey: ['publishers', viewerId],
    queryFn: () => api.publishers(token),
  })

  const storiesQuery = useInfiniteQuery({
    queryKey: ['stories', viewerId, section, scope],
    queryFn: ({ pageParam }) => api.stories(token, { category: section ?? undefined, scope, cursor: pageParam }),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.next_cursor ?? undefined,
    enabled: !searching && !publishersTab,
  })

  const searchQuery = useInfiniteQuery({
    queryKey: ['article-search', viewerId, searchFilter, activeQuery],
    queryFn: ({ pageParam }) => api.articles(token, {
      category: searchFilter === 'ALL' ? undefined : searchFilter,
      scope: 'ALL',
      query: activeQuery,
      cursor: pageParam,
    }),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.next_cursor ?? undefined,
    enabled: Boolean(activeQuery) && !queryPending,
  })

  const followMutation = useMutation({
    mutationFn: (codes: string[]) => {
      if (!token) throw new Error('로그인 후 언론사를 관리할 수 있어요.')
      return api.replaceFollowedPublishers(token, codes)
    },
    onSuccess: async (codes) => {
      if (!session) return
      const followed = new Set(codes)
      queryClient.setQueryData<Publisher[]>(
        ['publishers', viewerId],
        (current = []) => current.map((publisher) => ({
          ...publisher,
          is_followed: followed.has(publisher.code),
        })),
      )
      await queryClient.invalidateQueries({ queryKey: ['stories', viewerId] })
      setSourcesOpen(false)
    },
  })

  // 구독 / 구독 중 on the 언론사 tab: one publisher added to or removed from the follow set.
  const subscriptionMutation = useMutation({
    mutationFn: ({ code, follow }: { code: string; follow: boolean }) => {
      if (!token) throw new Error('로그인 후 언론사를 구독할 수 있어요.')
      const current = orderedPublishers(publisherQuery.data ?? [], 'SUBSCRIBED').map((p) => p.code).filter((c) => c !== code)
      return api.replaceFollowedPublishers(token, follow ? [...current, code] : current)
    },
    onSuccess: async (codes) => {
      const followed = new Set(codes)
      queryClient.setQueryData<Publisher[]>(['publishers', viewerId], (current = []) => current.map((publisher) => ({
        ...publisher,
        is_followed: followed.has(publisher.code),
        follow_order: codes.indexOf(publisher.code) >= 0 ? codes.indexOf(publisher.code) : null,
      })))
      void queryClient.invalidateQueries({ queryKey: ['publishers', viewerId] })
      await queryClient.invalidateQueries({ queryKey: ['stories', viewerId] })
    },
  })
  const subscriptionControls: SubscriptionControls = {
    onToggle: (publisher) => {
      if (!session) return toLogin()
      subscriptionMutation.mutate({ code: publisher.code, follow: !publisher.is_followed })
    },
    pendingCode: subscriptionMutation.isPending ? subscriptionMutation.variables?.code : undefined,
    errorCode: subscriptionMutation.isError ? subscriptionMutation.variables?.code : undefined,
  }

  const blocks = useMemo(() => feedBlocks(storiesQuery.data?.pages.map((page) => page.items) ?? []), [storiesQuery.data])
  const searchResults = searchQuery.data?.pages.flatMap((page) => page.items) ?? []
  const followedCount = publisherQuery.data?.filter((publisher) => publisher.is_followed).length ?? 0

  function toLogin() {
    navigate('/login', { state: { from: `${location.pathname}${location.search}` } })
  }

  function chooseScope(next: FeedScope) {
    if (next === 'FOLLOWING' && !session) return toLogin()
    const updated = new URLSearchParams(params)
    if (next === 'FOLLOWING') updated.set('scope', 'following')
    else updated.delete('scope')
    updated.delete('q')
    setParams(updated)
  }

  function openSources() {
    if (!session) return toLogin()
    followMutation.reset()
    setSourcesOpen(true)
  }

  function sectionHref(category: NewsCategory | null) {
    const updated = new URLSearchParams()
    if (category) updated.set('category', category)
    if (scope === 'FOLLOWING') updated.set('scope', 'following')
    const query = updated.toString()
    return query ? `/?${query}` : '/'
  }

  function updateQuery(value: string) {
    const nextNormalized = value.trim().replace(/\s+/g, ' ')
    if (!activeQuery && !normalizedInput && nextNormalized) setSearchFilter('ALL')
    setQueryInput(value)
    if (!nextNormalized) setActiveQuery('')
  }

  function submitSearch(event: FormEvent) {
    event.preventDefault()
    if (isComposing) return
    if (normalizedInput) {
      if (normalizedInput !== activeQuery) setSearchFilter('ALL')
      setActiveQuery(normalizedInput)
    }
  }

  return (
    <AppShell>
      <div className="mx-auto w-full max-w-[1200px] gap-12 px-[18px] sm:px-8 lg:grid lg:grid-cols-[minmax(0,1fr)_320px]">
      <main className="min-w-0">
        <div className="flex flex-col gap-3 pb-2 pt-4 sm:flex-row sm:items-center sm:gap-6 sm:pb-3 sm:pt-8">
          <h1 className="shrink-0 whitespace-nowrap text-[25px] font-extrabold md:text-[28px] md:tracking-[-0.02em]">뉴스</h1>
          <form className="relative w-full sm:ml-auto sm:max-w-sm" role="search" onSubmit={submitSearch}>
            <Search className="pointer-events-none absolute left-3.5 top-1/2 -translate-y-1/2 text-[var(--muted)]" size={17} aria-hidden="true" />
            <input
              type="search"
              aria-label="기사 검색"
              placeholder="기사, 언론사, 본문 검색"
              value={queryInput}
              onChange={(event) => updateQuery(event.target.value)}
              onCompositionStart={() => setIsComposing(true)}
              onCompositionEnd={(event) => {
                setQueryInput(event.currentTarget.value)
                setIsComposing(false)
              }}
              onKeyDown={(event) => {
                if (event.key === 'Enter' && event.nativeEvent.isComposing) event.preventDefault()
              }}
              className="h-12 w-full rounded-xl bg-[var(--inset)] pl-10 pr-10 text-[15px] font-medium outline-none placeholder:text-[14px] placeholder:font-normal md:h-11 md:placeholder:text-[15px] placeholder:text-[var(--muted)] focus:ring-2 focus:ring-[var(--line)] [&::-webkit-search-cancel-button]:hidden"
            />
            {queryInput && (
              <button
                type="button"
                aria-label="검색어 지우기"
                onClick={() => updateQuery('')}
                className="absolute right-1.5 top-1/2 grid size-8 -translate-y-1/2 place-items-center rounded-full text-[var(--muted)] hover:text-[var(--ink)]"
              >
                <X size={16} />
              </button>
            )}
          </form>
        </div>

        {searching ? (
          <nav className="flex border-b border-[var(--line)]" aria-label="검색 필터">
            {(['ALL', ...NEWS_CATEGORIES] as const).map((filter) => (
              <button
                key={filter}
                type="button"
                aria-pressed={searchFilter === filter}
                onClick={() => setSearchFilter(filter)}
                className={cn(
                  'flex h-11 flex-1 flex-col items-center justify-end gap-2 text-[13px] md:h-12',
                  searchFilter === filter ? 'font-bold text-[var(--ink)]' : 'font-medium text-[var(--muted)] hover:text-[var(--ink)]',
                )}
              >
                {filter === 'ALL' ? '전체' : categoryLabel(filter)}
                <span className={cn('h-0.5 w-[22px] rounded-full', searchFilter === filter ? 'bg-[var(--ink-diff)]' : 'bg-transparent')} />
              </button>
            ))}
          </nav>
        ) : (
          <div className="flex flex-col border-b border-[var(--line)] md:flex-row md:items-center">
            <nav className="-mx-[18px] flex overflow-x-auto px-2 [scrollbar-width:none] sm:-mx-8 sm:px-5 md:mx-0 md:px-0 [&::-webkit-scrollbar]:hidden" aria-label="뉴스 분야">
              {([null, ...NEWS_CATEGORIES] as const).map((category) => {
                const active = !publishersTab && section === category
                return (
                  <Link
                    key={category ?? 'ALL'}
                    to={sectionHref(category)}
                    aria-current={active ? 'page' : undefined}
                    className={cn(
                      'flex h-[50px] shrink-0 flex-col items-center justify-end gap-[7px] whitespace-nowrap px-3 text-[15px]',
                      active ? 'font-extrabold text-[var(--ink)]' : 'font-semibold text-[var(--muted)] hover:text-[var(--ink)]',
                    )}
                  >
                    {category ? categoryLabel(category) : '전체 뉴스'}
                    <span className={cn('h-0.5', active ? 'w-6 bg-[var(--ink)]' : 'w-px bg-transparent')} />
                  </Link>
                )
              })}
              <Link
                to="/?section=publishers"
                aria-current={publishersTab ? 'page' : undefined}
                className={cn(
                  'flex h-[50px] shrink-0 flex-col items-center justify-end gap-[7px] whitespace-nowrap px-3 text-[15px]',
                  publishersTab ? 'font-extrabold text-[var(--ink)]' : 'font-semibold text-[var(--muted)] hover:text-[var(--ink)]',
                )}
              >
                언론사
                <span className={cn('h-0.5', publishersTab ? 'w-6 bg-[var(--ink)]' : 'w-px bg-transparent')} />
              </Link>
            </nav>
            {!publishersTab && <div className="flex items-center gap-1 whitespace-nowrap py-2 text-[13px] md:ml-auto md:py-0" aria-label="피드 범위" role="group">
              {(['ALL', 'FOLLOWING'] as const).map((value) => (
                <button
                  key={value}
                  type="button"
                  aria-pressed={scope === value}
                  onClick={() => chooseScope(value)}
                  className={cn(
                    'rounded-full px-3 py-1.5',
                    scope === value ? 'bg-[var(--inset)] font-semibold text-[var(--ink)]' : 'text-[var(--muted)] hover:text-[var(--ink)]',
                  )}
                >
                  {value === 'ALL' ? '최신' : followedCount ? `구독 · ${followedCount}곳` : '구독'}
                </button>
              ))}
              <span className="mx-1 hidden h-3.5 w-px bg-[var(--line)] md:block" />
              <button type="button" onClick={openSources} className="ml-auto px-2 py-1.5 text-[var(--muted)] hover:text-[var(--ink)] md:ml-0">
                언론사 관리
              </button>
            </div>}
          </div>
        )}

        {searching ? (
          !activeQuery || queryPending || searchQuery.isLoading ? <LoadingFeed /> : (
            <SearchResults
              filter={searchFilter}
              query={activeQuery}
              articles={searchResults}
              isError={searchQuery.isError}
              isFetchingNextPage={searchQuery.isFetchingNextPage}
              hasNextPage={searchQuery.hasNextPage}
              onRetry={() => void searchQuery.refetch()}
              onLoadMore={() => void searchQuery.fetchNextPage()}
              onShowAll={() => setSearchFilter('ALL')}
            />
          )
        ) : publisherCode ? (
          <PublisherArticlesPage
            code={publisherCode}
            publisher={publisherQuery.data?.find((p) => p.code === publisherCode)}
            token={token}
            viewerId={viewerId}
            controls={subscriptionControls}
          />
        ) : publishersTab ? (
          <PublisherDirectory
            publishers={publisherQuery.data ?? []}
            isLoading={publisherQuery.isLoading}
            isError={publisherQuery.isError}
            onRetry={() => void publisherQuery.refetch()}
            controls={subscriptionControls}
          />
        ) : storiesQuery.isLoading ? <LoadingFeed /> : storiesQuery.isError && !blocks.length ? (
          <FeedMessage title="뉴스를 불러오지 못했어요" detail="잠시 후 다시 시도해 주세요." action="다시 시도" onAction={() => void storiesQuery.refetch()} />
        ) : !blocks.length ? (
          scope === 'FOLLOWING' && followedCount === 0 ? (
            <FeedMessage title="구독한 언론사가 없어요" detail="자주 읽는 언론사를 선택해 구독 피드를 만들어 보세요." action="언론사 관리" onAction={openSources} />
          ) : scope === 'FOLLOWING' ? (
            <FeedMessage title="새 기사가 없어요" detail="이 분야에는 구독한 언론사의 새 기사가 없어요." action="최신 기사 보기" onAction={() => chooseScope('ALL')} />
          ) : (
            <FeedMessage title="표시할 뉴스가 없어요" detail="다른 분야의 뉴스를 둘러보세요" />
          )
        ) : (
          <section aria-label="뉴스 목록" className="pb-6">
            {section === null && <HomeHighlightLines token={token} viewerId={viewerId} />}
            {section === null && !readerCoachSeen && <ReadingGuideCard onClick={resetTutorials} />}
            {blocks.map((block, index) => (
              <div key={block.key}>
                {block.kind === 'headline' && blocks[index - 1]?.kind === 'headline' && <hr className="border-[var(--line)]/70" />}
                {block.kind === 'headline'
                  ? <StoryHeadline story={block.story} />
                  : <div className="grid grid-cols-2 gap-3 py-3.5 sm:gap-6 md:py-5">{block.stories.map((story) => <StoryPhotoCard key={story.story_key} story={story} />)}</div>}
              </div>
            ))}
            {storiesQuery.hasNextPage && (
              <MoreButton busy={storiesQuery.isFetchingNextPage} onClick={() => void storiesQuery.fetchNextPage()} />
            )}
            {storiesQuery.isFetchNextPageError && (
              <p className="py-4 text-center text-xs text-[var(--danger)]">다음 기사를 불러오지 못했어요.</p>
            )}
          </section>
        )}
      </main>
      <aside className="hidden pt-[104px] lg:block" aria-label="오늘의 브리핑">
        <div className="sticky top-20 flex max-h-[calc(100vh-6rem)] flex-col gap-7 overflow-y-auto pb-6 [scrollbar-width:thin]">
          <BriefingRail token={token} viewerId={viewerId} />
          <SubscribedPublishers
            publishers={publisherQuery.data ?? []}
            signedIn={Boolean(session)}
            token={token}
            viewerId={viewerId}
            onManage={openSources}
          />
        </div>
      </aside>
      </div>
      {sourcesOpen && (
        <ManageSourcesDialog
          open
          publishers={publisherQuery.data ?? []}
          isSaving={followMutation.isPending}
          errorMessage={followMutation.isError ? '언론사 설정을 저장하지 못했어요. 다시 시도해 주세요.' : undefined}
          onClose={() => setSourcesOpen(false)}
          onSave={(codes) => followMutation.mutate(codes)}
        />
      )}
    </AppShell>
  )
}

function StoryLink({ article, className, children }: { article: ArticleSummary; className?: string; children: ReactNode }) {
  const location = useLocation()
  return (
    <Link to={`/articles/${article.id}`} state={articleRouteState(location.pathname, location.search)} className={cn('group block', className)}>
      {children}
    </Link>
  )
}

function Byline({ story }: { story: StorySummary }) {
  return (
    <p className="mt-1.5 truncate text-[10.5px] leading-[14px] text-[var(--muted)] md:text-xs md:leading-4">
      {story.representative_article.publisher.name}
      {story.publisher_count > 1 && <span className="text-[10px] md:text-xs"> · {story.publisher_count}개 언론사</span>}
    </p>
  )
}

function StoryHeadline({ story }: { story: StorySummary }) {
  return (
    <StoryLink article={story.representative_article} className="py-3.5 md:py-4">
      <h2 className="line-clamp-2 text-[15.5px] font-semibold leading-[22px] md:text-[17px] md:leading-[26px] group-hover:underline group-hover:decoration-[var(--line)] group-hover:underline-offset-4">
        {story.representative_article.title}
      </h2>
      <Byline story={story} />
    </StoryLink>
  )
}

function StoryPhotoCard({ story }: { story: StorySummary }) {
  const article = story.representative_article
  const [failed, setFailed] = useState(!hasThumbnail(story))
  return (
    <StoryLink article={article}>
      {!failed && (
        <img
          src={article.thumbnail_url ?? ''}
          alt=""
          loading="lazy"
          onError={() => setFailed(true)}
          className="mb-[9px] aspect-video w-full rounded-lg bg-[var(--inset)] object-cover md:mb-3"
        />
      )}
      <h2 className="line-clamp-2 text-[14.5px] font-semibold leading-[21px] md:text-base md:leading-6 group-hover:underline group-hover:decoration-[var(--line)] group-hover:underline-offset-4">
        {article.title}
      </h2>
      <Byline story={story} />
    </StoryLink>
  )
}

function SearchResults({ filter, query, articles, isError, isFetchingNextPage, hasNextPage, onRetry, onLoadMore, onShowAll }: {
  filter: SearchFilter
  query: string
  articles: ArticleSummary[]
  isError: boolean
  isFetchingNextPage: boolean
  hasNextPage: boolean
  onRetry: () => void
  onLoadMore: () => void
  onShowAll: () => void
}) {
  const label = filter === 'ALL' ? '전체' : categoryLabel(filter)
  if (isError && !articles.length) {
    return <FeedMessage title="검색 결과를 불러오지 못했어요" detail="잠시 후 다시 시도해 주세요." action="다시 시도" onAction={onRetry} />
  }
  return (
    <section aria-label={`${label} 검색 결과`} className="pb-6">
      {articles.map((article, index) => (
        <div key={article.id}>
          {index > 0 && <hr className="border-[var(--line)]/65" />}
          <StoryLink article={article} className="py-3.5 md:py-4">
            <h2 className="line-clamp-3 text-[15.5px] font-semibold leading-[22px] md:text-base md:leading-6 group-hover:underline group-hover:decoration-[var(--line)] group-hover:underline-offset-4">{article.title}</h2>
            <p className="mt-[5px] text-[11px] leading-4 text-[var(--muted)] md:mt-1.5 md:text-xs">{article.publisher.name} · {categoryLabel(article.category)}</p>
            {article.search_excerpt && <p className="mt-[5px] line-clamp-2 text-xs leading-[18px] text-[var(--muted)] md:mt-1.5 md:text-[13px] md:leading-5">{article.search_excerpt}</p>}
          </StoryLink>
        </div>
      ))}
      {!articles.length && (filter === 'ALL' ? (
        <FeedMessage title="검색 결과가 없어요" detail={`‘${query}’와 일치하는 기사를 찾지 못했어요. 다른 검색어나 맞춤법을 확인해 보세요.`} />
      ) : (
        <div className="grid justify-items-start gap-2.5 py-6 text-[13px]">
          <p className="text-[var(--muted)]">{label} 분야에는 일치하는 기사가 없어요.</p>
          <button type="button" onClick={onShowAll} className="font-semibold text-[var(--accent)] hover:underline">전체 검색 결과 보기</button>
        </div>
      ))}
      {hasNextPage && <MoreButton busy={isFetchingNextPage} onClick={onLoadMore} />}
    </section>
  )
}

function MoreButton({ busy, onClick }: { busy: boolean; onClick: () => void }) {
  return (
    <button
      type="button"
      disabled={busy}
      onClick={onClick}
      className="mt-2 flex w-full items-center justify-center gap-2 rounded-xl py-4 text-[13px] font-semibold text-[var(--accent)] hover:bg-[var(--inset)] disabled:text-[var(--muted)]"
    >
      {busy ? <><LoaderCircle className="animate-spin" size={15} /> 불러오는 중…</> : '기사 더 보기'}
    </button>
  )
}

function FeedMessage({ title, detail, action, onAction }: { title: string; detail: string; action?: string; onAction?: () => void }) {
  return (
    <div className="flex flex-col items-center gap-2.5 px-8 py-20 text-center">
      <p className="font-semibold">{title}</p>
      <p className="text-[13px] leading-5 text-[var(--muted)]">{detail}</p>
      {action && onAction && (
        <button type="button" onClick={onAction}
          className="mt-1 rounded-full border border-[var(--line)] px-4 py-2.5 text-[13px] font-medium hover:bg-[var(--inset)]">
          {action}
        </button>
      )}
    </div>
  )
}

function LoadingFeed() {
  return (
    <div className="grid gap-3.5 py-5" aria-label="불러오는 중" role="status">
      {[0, 1, 2, 3, 4].map((i) => (
        <div key={i} className="rounded-[10px] bg-[var(--inset)] p-4">
          <div className="h-2.5 w-1/3 rounded-full bg-[var(--line)]" />
          <div className="mt-3 h-5 rounded-md bg-[var(--line)]" />
          <div className="mt-2 h-5 w-3/4 rounded-md bg-[var(--line)]" />
        </div>
      ))}
    </div>
  )
}
