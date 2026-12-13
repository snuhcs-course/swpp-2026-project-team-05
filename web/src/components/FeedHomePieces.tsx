import { useQuery } from '@tanstack/react-query'
import { BookOpen, ChevronRight, LoaderCircle } from 'lucide-react'
import { useEffect, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { api } from '../lib/api'
import { articleRouteState } from '../lib/navigation'
import { orderedPublishers } from '../lib/publishers'
import type { ArticleSummary, Publisher } from '../lib/types'
import { cn } from '../lib/utils'
import { PublisherArticleGroup } from './PublisherArticleGroup'
import { PublisherLogo } from './PublisherLogo'
import { ISSUE_INITIAL_DELAY_MS, RotatingHeadlines } from './RotatingHeadlines'

function HighlightLine({ label, article }: { label?: '속보' | '이슈'; article: ArticleSummary }) {
  const location = useLocation()
  return (
    <Link to={`/articles/${article.id}`} state={articleRouteState(location.pathname, location.search)}
      className="group flex h-9 min-w-0 items-center text-[13.5px]">
      {label && <HighlightLabel label={label} />}
      <span className="min-w-0 flex-1 truncate group-hover:underline group-hover:underline-offset-4">{article.title}</span>
    </Link>
  )
}

function HighlightLabel({ label }: { label: '속보' | '이슈' }) {
  return <span className={cn('w-9 shrink-0 text-[11px] font-bold', label === '속보' ? 'text-[#E75A3B]' : 'text-[#4E83C9]')}>{label}</span>
}

/** 속보 and 이슈 lines from Home (android PortalHomeScreen home-highlights); nothing when there are none. The breaking
 * line disappears when it expires. */
export function HomeHighlightLines({ token, viewerId }: { token?: string; viewerId: string }) {
  const query = useQuery({ queryKey: ['home-highlights', viewerId], queryFn: () => api.homeHighlights(token), staleTime: 60_000, retry: false })
  const page = query.data
  const lifetime = page?.breaking ? Date.parse(page.breaking.expires_at) - Date.parse(page.generated_at) : NaN
  const deadline = Number.isFinite(lifetime) ? query.dataUpdatedAt + lifetime : 0
  const [now, setNow] = useState(() => Date.now())
  useEffect(() => {
    if (!deadline) return
    const timer = window.setTimeout(() => setNow(Date.now()), Math.max(0, deadline - Date.now()) + 50)
    return () => window.clearTimeout(timer)
  }, [deadline])
  const breaking = page?.breaking && deadline > Math.max(now, query.dataUpdatedAt) ? page.breaking : null
  const issues = page?.issues ?? (page?.issue ? [page.issue] : [])
  if (!breaking && !issues.length) return null
  return (
    <section aria-label="속보와 이슈" className="border-b border-[var(--line)]/70 py-2">
      {breaking && <HighlightLine label="속보" article={breaking.article} />}
      {issues.length > 0 && (
        <div className="flex items-center">
          <HighlightLabel label="이슈" />
          <RotatingHeadlines items={issues} rows={1} initialDelay={ISSUE_INITIAL_DELAY_MS} label="이슈" className="h-9 min-w-0 flex-1 overflow-hidden">
            {(issue) => <HighlightLine article={issue.story.representative_article} />}
          </RotatingHeadlines>
        </div>
      )}
    </section>
  )
}

/** "FrameLESS로 기사 읽기" (android AnalysisGuideCard): replays the introduction and the reader coach. */
export function ReadingGuideCard({ onClick }: { onClick: () => void }) {
  return (
    <button type="button" onClick={onClick}
      className="mt-4 flex w-full items-center gap-[11px] rounded-[15px] bg-[var(--inset)] px-3.5 py-[13px] text-left hover:brightness-[0.98] md:gap-3 md:px-4 md:py-3.5">
      <span className="grid size-8 shrink-0 place-items-center rounded-full bg-[var(--tint-diff)] text-[var(--ink-diff)]"><BookOpen size={18} /></span>
      <span className="min-w-0 flex-1">
        <span className="block text-[12.5px] font-bold md:text-[13px]">FrameLESS로 기사 읽기</span>
        <span className="block text-[10.5px] text-[var(--muted)] md:text-xs">보라색 표현을 누르면 다른 보도의 표현을 함께 볼 수 있어요.</span>
      </span>
      <ChevronRight size={20} className="text-[var(--muted)]" />
    </button>
  )
}

/** 구독한 언론사 on Home (android PortalHomeScreen): subscribed logos as tabs, the chosen one's newest articles. */
export function SubscribedPublishers({ publishers, signedIn, token, viewerId, onManage }: {
  publishers: Publisher[]
  signedIn: boolean
  token?: string
  viewerId: string
  onManage: () => void
}) {
  const followed = signedIn ? orderedPublishers(publishers, 'SUBSCRIBED') : []
  const [chosen, setChosen] = useState<string | null>(null)
  const selected = followed.find((p) => p.code === chosen) ?? followed[0]
  const articles = useQuery({
    queryKey: ['publisher-home', viewerId, selected?.code],
    queryFn: () => api.articles(token, { publishers: [selected!.code], scope: 'ALL' }),
    enabled: Boolean(selected),
    staleTime: 60_000,
  })
  const items = (articles.data?.items ?? []).filter((a) => a.publisher.code === selected?.code)
  return (
    <section aria-labelledby="subscribed-title">
      <div className="mb-1 flex items-center">
        <h2 id="subscribed-title" className="flex-1 text-[15px] font-bold">구독한 언론사</h2>
        <button type="button" onClick={onManage} className="inline-flex items-center py-1.5 text-xs text-[var(--muted)] hover:text-[var(--ink)]">
          구독 관리 <ChevronRight size={15} />
        </button>
      </div>
      {!selected ? (
        <div className="py-2">
          <p className="text-sm font-semibold">{signedIn ? '자주 읽는 언론사를 구독해 보세요' : '관심 언론사의 소식을 한곳에서'}</p>
          <p className="mt-1.5 text-xs leading-[18px] text-[var(--muted)]">
            {signedIn ? '구독한 언론사의 최신 기사가 여기에 모여요.' : '로그인하고 언론사를 구독하면 최신 기사를 모아 볼 수 있어요.'}
          </p>
          <button type="button" onClick={onManage} className="mt-1.5 py-2 text-xs font-semibold text-[var(--ink-diff)] hover:underline">언론사 선택하기</button>
        </div>
      ) : (
        <>
          <div className="-mx-1 flex gap-2 overflow-x-auto px-1 pb-1" role="tablist" aria-label="구독한 언론사">
            {followed.map((publisher) => {
              const active = publisher.code === selected.code
              return (
                <button key={publisher.code} type="button" role="tab" aria-selected={active}
                  aria-label={`${publisher.name} 구독 뉴스`} onClick={() => setChosen(publisher.code)}
                  className="flex w-14 shrink-0 flex-col items-center py-1">
                  <PublisherLogo publisher={publisher} size={29} />
                  <span className={cn('mt-1 w-full truncate text-center text-[11px]', active ? 'font-semibold text-[var(--ink-diff)]' : 'text-[var(--muted)]')}>{publisher.name}</span>
                  <span className={cn('mt-[3px] h-0.5 w-[15px] rounded-[1px]', active ? 'bg-[var(--ink-diff)]' : 'bg-transparent')} />
                </button>
              )
            })}
          </div>
          {articles.isLoading ? (
            <div className="flex h-[90px] items-center justify-center text-[var(--muted)]" role="status" aria-label="불러오는 중"><LoaderCircle className="animate-spin" size={20} /></div>
          ) : articles.isError && !items.length ? (
            <div className="py-3 text-[13px]">
              <p className="text-[var(--muted)]">구독 뉴스를 불러오지 못했어요</p>
              <button type="button" onClick={() => void articles.refetch()} className="mt-1.5 font-semibold text-[var(--accent)] hover:underline">다시 시도</button>
            </div>
          ) : !items.length ? (
            <p className="rounded-2xl border border-[var(--line)] py-7 text-center text-[13px] text-[var(--muted)]">구독한 언론사의 새 기사를 기다리고 있어요</p>
          ) : (
            <PublisherArticleGroup articles={items} byline={selected.name} compact />
          )}
        </>
      )}
    </section>
  )
}
