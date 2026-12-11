import { useInfiniteQuery } from '@tanstack/react-query'
import { ArrowLeft, Check, ChevronRight, LoaderCircle, Plus } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { api } from '../lib/api'
import { articleRouteState } from '../lib/navigation'
import { orderedPublishers, type PublisherListFilter } from '../lib/publishers'
import type { Publisher } from '../lib/types'
import { categoryLabel, cn } from '../lib/utils'
import { PublisherArticleGroup } from './PublisherArticleGroup'
import { PublisherLogo } from './PublisherLogo'

export interface SubscriptionControls {
  onToggle: (publisher: Publisher) => void
  pendingCode?: string
  errorCode?: string
}

function Empty({ title, detail, action, onAction }: { title: string; detail: string; action?: string; onAction?: () => void }) {
  return (
    <div className="flex flex-col items-center gap-1.5 px-8 py-16 text-center">
      <p className="text-[15px] font-bold">{title}</p>
      <p className="text-[11.5px] leading-[18px] text-[var(--muted)] md:text-xs">{detail}</p>
      {action && onAction && (
        <button type="button" onClick={onAction} className="mt-1 p-3.5 text-xs md:px-3 md:py-2 font-bold text-[var(--accent)] hover:underline">{action}</button>
      )}
    </div>
  )
}

function Spinner() {
  return <div className="flex justify-center py-6 text-[var(--muted)]" role="status" aria-label="불러오는 중"><LoaderCircle className="animate-spin" size={22} /></div>
}

/** 구독 / 구독 중 (android SubscriptionButton). */
export function SubscriptionButton({ publisher, controls }: { publisher: Publisher; controls: SubscriptionControls }) {
  const followed = Boolean(publisher.is_followed)
  const pending = controls.pendingCode === publisher.code
  return (
    <button
      type="button"
      aria-pressed={followed}
      aria-label={`${publisher.name} ${followed ? '구독 취소' : '구독'}`}
      disabled={Boolean(controls.pendingCode)}
      onClick={() => controls.onToggle(publisher)}
      className={cn(
        'inline-flex h-12 min-w-[92px] md:h-10 shrink-0 items-center justify-center gap-1.5 rounded-lg px-2 text-[13px] font-medium hover:bg-[var(--inset)] disabled:opacity-60',
        followed ? 'text-[var(--muted)]' : 'text-[var(--ink)]',
      )}
    >
      {pending ? <LoaderCircle className="animate-spin" size={15} /> : followed ? <Check size={15} /> : <Plus size={15} />}
      {followed ? '구독 중' : '구독'}
    </button>
  )
}

/** The 언론사 tab (android PublisherDirectory): every publisher 가나다순 or the subscribed ones, each with its newest
 * articles and a subscribe button. */
export function PublisherDirectory({ publishers, isLoading, isError, onRetry, controls }: {
  publishers: Publisher[]
  isLoading: boolean
  isError: boolean
  onRetry: () => void
  controls: SubscriptionControls
}) {
  const [filter, setFilter] = useState<PublisherListFilter>('ALL')
  const visible = orderedPublishers(publishers, filter)
  return (
    <section aria-label="언론사 목록" className="pb-8">
      <div className="flex items-center justify-between py-4">
        <div className="flex rounded-xl bg-[var(--inset)] p-1" role="tablist" aria-label="언론사 보기">
          {(['ALL', 'SUBSCRIBED'] as const).map((option) => (
            <button
              key={option}
              type="button"
              role="tab"
              aria-selected={filter === option}
              onClick={() => setFilter(option)}
              className={cn(
                'h-10 w-[84px] rounded-[9px] text-sm md:h-9',
                filter === option ? 'bg-[var(--card)] font-semibold text-[var(--ink)] shadow-sm' : 'font-medium text-[var(--muted)] hover:text-[var(--ink)]',
              )}
            >{option === 'ALL' ? '전체' : '구독'}</button>
          ))}
        </div>
        <span className="text-xs text-[var(--muted)]">{filter === 'ALL' ? '가나다순' : '구독한 순서'}</span>
      </div>
      {!publishers.length ? (
        isLoading ? <Spinner />
          : isError ? <Empty title="언론사를 불러오지 못했어요" detail="잠시 후 다시 시도해 주세요." action="다시 시도" onAction={onRetry} />
            : <Empty title="표시할 언론사가 없어요" detail="새 기사가 들어오면 이곳에서 볼 수 있어요" />
      ) : !visible.length ? (
        <Empty title="아직 구독한 언론사가 없어요" detail="관심 있는 언론사를 구독해 보세요" action="전체 언론사 보기" onAction={() => setFilter('ALL')} />
      ) : (
        <div className="grid gap-x-10 border-t border-[var(--line)] md:grid-cols-2">
          {visible.map((publisher) => <PublisherBlock key={publisher.code} publisher={publisher} controls={controls} />)}
        </div>
      )}
    </section>
  )
}

function PublisherBlock({ publisher, controls }: { publisher: Publisher; controls: SubscriptionControls }) {
  const previews = publisher.recent_articles?.slice(0, 5) ?? []
  return (
    <article className="min-w-0 border-b border-[var(--line)] py-5" aria-label={publisher.name}>
      <div className="flex items-center gap-3">
        <Link to={`/?section=publishers&publisher=${encodeURIComponent(publisher.code)}`}
          aria-label={`${publisher.name} 기사 보기`}
          className="group flex min-h-12 min-w-0 flex-1 items-center gap-3">
          <PublisherLogo publisher={publisher} size={40} />
          <span className="truncate text-[17px] font-bold group-hover:underline group-hover:underline-offset-4">{publisher.name}</span>
          <ChevronRight size={14} className="shrink-0 text-[var(--muted)]" />
        </Link>
        <SubscriptionButton publisher={publisher} controls={controls} />
      </div>
      {controls.errorCode === publisher.code && (
        <p className="mt-2 text-xs text-[var(--danger)]" role="alert">언론사 설정을 저장하지 못했어요.</p>
      )}
      <div className="mt-3.5 md:mt-3">
        {previews.length
          ? <PublisherArticleGroup articles={previews} />
          : <p className="py-1 text-xs text-[var(--muted)]">최근 기사를 준비하고 있어요</p>}
      </div>
    </article>
  )
}

/** One publisher's articles, newest first (android PublisherPage). */
export function PublisherArticlesPage({ code, publisher, token, viewerId, controls }: {
  code: string
  publisher?: Publisher
  token?: string
  viewerId: string
  controls: SubscriptionControls
}) {
  const location = useLocation()
  const query = useInfiniteQuery({
    queryKey: ['publisher-articles', viewerId, code],
    queryFn: ({ pageParam }) => api.articles(token, { publishers: [code], scope: 'ALL', cursor: pageParam }),
    initialPageParam: undefined as string | undefined,
    getNextPageParam: (lastPage) => lastPage.next_cursor ?? undefined,
  })
  const articles = (query.data?.pages.flatMap((page) => page.items) ?? []).filter((a) => a.publisher.code === code)
  const shown = publisher ?? { code, name: articles[0]?.publisher.name ?? code, logo_url: '' }
  return (
    <section aria-label={`${shown.name} 기사`} className="pb-8">
      <Link to="/?section=publishers" className="mt-5 inline-flex items-center gap-1.5 text-lg font-bold hover:text-[var(--ink)] md:text-sm md:font-normal md:text-[var(--muted)]" aria-label="언론사 목록으로 돌아가기">
        <ArrowLeft size={16} /> 언론사
      </Link>
      <div className="flex items-center gap-3 border-b border-[var(--line)] py-5">
        <PublisherLogo publisher={shown} size={40} />
        <h2 className="flex-1 truncate text-xl font-extrabold">{shown.name}</h2>
        {publisher && <SubscriptionButton publisher={publisher} controls={controls} />}
      </div>
      {controls.errorCode === code && <p className="pt-3 text-xs text-[var(--danger)]" role="alert">언론사 설정을 저장하지 못했어요.</p>}
      {query.isLoading ? <Spinner />
        : query.isError && !articles.length ? <Empty title="기사를 불러오지 못했어요" detail="잠시 후 다시 시도해 주세요." action="다시 시도" onAction={() => void query.refetch()} />
          : !articles.length ? <Empty title="표시할 기사가 없어요" detail="새 기사가 들어오면 이곳에 표시됩니다" />
            : (
              <>
                {articles.map((article, index) => (
                  <div key={article.id}>
                    {index > 0 && <hr className="border-[var(--line)]" />}
                    <Link to={`/articles/${article.id}`} state={articleRouteState(location.pathname, location.search)} className="group flex items-center gap-3 py-[15px] md:py-4">
                      <span className="min-w-0 flex-1">
                        <span className="line-clamp-2 text-[15px] font-semibold leading-[21px] group-hover:underline group-hover:underline-offset-4">{article.title}</span>
                        <span className="mt-1.5 block text-[10.5px] text-[var(--muted)] md:text-[11px]">{categoryLabel(article.category)}</span>
                      </span>
                      {article.thumbnail_url && /^https?:\/\//i.test(article.thumbnail_url) && (
                        <img src={article.thumbnail_url} alt="" loading="lazy" className="h-[60px] w-20 shrink-0 rounded-md bg-[var(--inset)] object-cover"
                          onError={(event) => { event.currentTarget.style.display = 'none' }} />
                      )}
                    </Link>
                  </div>
                ))}
                {query.hasNextPage && (
                  <button type="button" disabled={query.isFetchingNextPage} onClick={() => void query.fetchNextPage()}
                    className="mt-2 flex w-full items-center justify-start gap-2 rounded-xl px-[18px] py-4 text-xs font-bold text-[var(--accent)] md:justify-center md:px-0 md:text-[13px] md:font-semibold hover:bg-[var(--inset)] disabled:text-[var(--muted)]">
                    {query.isFetchingNextPage ? <><LoaderCircle className="animate-spin" size={15} /> 불러오는 중…</> : '기사 더 보기'}
                  </button>
                )}
              </>
            )}
    </section>
  )
}
