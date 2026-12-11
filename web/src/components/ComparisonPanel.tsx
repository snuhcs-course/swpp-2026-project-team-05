import { ChevronDown, ChevronRight, ExternalLink } from 'lucide-react'
import { useMemo, useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import {
  bucketTitle, currentSection, glanceSections, listedBuckets, pagesInOrder, pairDescription, pairEvidence,
  passageExcerpt, stanceLabel, type GlanceSection,
} from '../lib/comparison'
import { comparisonArticleRouteState } from '../lib/navigation'
import type { ArticleDetail, ComparisonArticle, Finding } from '../lib/types'
import { cn } from '../lib/utils'
import { PublisherLogo } from './PublisherLogo'

/**
 * "다른 보도와 비교": the highlight in this article, then the other outlets' wordings under 기준 / 비판·우려 /
 * 옹호·기대 / 중립 / 그 밖의 표현 (android EditorialFindingSheet). A row opens its passage in place; ↑/↓ move to
 * the next or previous outlet.
 */
export function ComparisonPanel({ finding, article }: { finding: Finding; article: ArticleDetail }) {
  const ordered = useMemo(() => ({ ...finding, comparison_articles: pagesInOrder(finding) }), [finding])
  const sections = useMemo(() => glanceSections(ordered, article.id), [ordered, article.id])
  const own = currentSection(sections)
  const buckets = useMemo(() => listedBuckets(sections), [sections])
  const rowOrder = useMemo(() => buckets.flat().flatMap((s) => s.versions.flatMap((v) => v.pages)), [buckets])
  const [open, setOpen] = useState<number | null>(null)
  const pages = ordered.comparison_articles
  const showOverview = pages.every((page) => !pairDescription(page)) && ordered.comparison_overview.trim()

  const step = (direction: 1 | -1) => {
    if (!rowOrder.length) return
    const at = open === null ? -1 : rowOrder.indexOf(open)
    const next = Math.min(rowOrder.length - 1, Math.max(0, at + direction))
    setOpen(rowOrder[next])
  }
  return (
    <div
      onKeyDown={(event) => {
        if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
          if (open === null) return
          event.preventDefault()
          step(event.key === 'ArrowDown' ? 1 : -1)
        }
      }}
    >
      <CurrentReference finding={finding} article={article} section={own} />
      {showOverview && <p className="mb-5 text-xs leading-5 text-[var(--muted)]">{ordered.comparison_overview}</p>}
      {pages.length === 0 && <p className="py-4 text-sm text-[var(--muted)]">비교할 다른 보도가 아직 없어요.</p>}
      {buckets.map((bucket, index) => {
        const heading = { ...bucket[0], versions: bucket.flatMap((s) => s.versions) }
        const count = new Set(heading.versions.flatMap((v) => v.pages.map((i) => pages[i].publisher.code || pages[i].publisher.name))).size
        return (
          <section key={index} aria-label={bucketTitle(heading)} className={cn('pb-5', index > 0 && 'border-t border-[var(--line)]/70 pt-5')}>
            <div className="mb-2 flex items-center gap-2">
              <h3 className="flex-1 text-xs font-semibold leading-[19px] text-[var(--ink)] lg:leading-4">{bucketTitle(heading)}</h3>
              <span className="text-[11px] text-[var(--muted)]">{count}곳</span>
            </div>
            {bucket.map((section) => section.versions.flatMap((v) => v.pages).map((i) => (
              <WordingRow
                key={pages[i].article_id}
                page={pages[i]}
                section={section}
                active={open === i}
                onToggle={() => setOpen(open === i ? null : i)}
              />
            )))}
          </section>
        )
      })}
    </div>
  )
}

function CurrentReference({ finding, article, section }: { finding: Finding; article: ArticleDetail; section?: GlanceSection }) {
  const membership = !section || section.kind === 'BASE' ? '' : section.kind === 'GROUP' ? stanceLabel(section.stance) : section.headline
  return (
    <div className="mb-6 rounded-xl bg-[var(--inset)] px-3.5 pb-[31px] pt-5 lg:px-4 lg:py-4" data-testid="comparison-current-reference">
      <div className="flex items-center gap-[7px] lg:gap-2">
        <PublisherLogo publisher={article.publisher} size={23} />
        <span className="text-[11px] text-[var(--muted)]">{article.publisher.name} · 현재 기사</span>
      </div>
      <p className="mt-[9px] text-[17px] font-medium leading-[27px] text-[var(--ink-diff)] lg:mt-2.5 lg:leading-7">“{finding.source.marker.text}”</p>
      {membership && <p className="mt-[7px] text-[11px] leading-[18px] text-[var(--muted)] lg:mt-1.5 lg:leading-4">{membership}</p>}
      {finding.explanation.trim() && <p className="mt-[9px] text-xs leading-[21px] text-[var(--muted)] lg:mt-2 lg:leading-5">{finding.explanation}</p>}
    </div>
  )
}

function WordingRow({ page, section, active, onToggle }: {
  page: ComparisonArticle
  section: GlanceSection
  active: boolean
  onToggle: () => void
}) {
  const phrase = pairEvidence(page)?.marker.text || page.title
  return (
    <div>
      <button
        type="button"
        aria-expanded={active}
        aria-label={`${page.publisher.name}: ${phrase}`}
        onClick={onToggle}
        className="flex min-h-[60px] w-full items-center gap-2.5 rounded-lg py-2.5 pr-1 text-left hover:bg-[var(--inset)]/60 focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ink-diff)]"
      >
        <span className={cn('h-[21px] w-[3px] shrink-0 rounded-full', active ? 'bg-[var(--ink-diff)]' : 'bg-transparent')} />
        <PublisherLogo publisher={page.publisher} size={25} />
        <span className="grid min-w-0 flex-1 gap-[3px] lg:gap-0.5">
          <span className="text-[11px] leading-4 text-[var(--muted)]">{page.publisher.name}</span>
          <span className={cn('text-[15px] leading-6', active ? 'font-medium text-[var(--ink-diff)]' : 'text-[var(--ink)]')}>{phrase}</span>
        </span>
        {active ? <ChevronDown size={15} className="text-[var(--muted)]" /> : <ChevronRight size={15} className="text-[var(--muted)]" />}
      </button>
      {active && <ComparisonDetail page={page} headline={section.kind === 'GROUP' ? section.headline : ''} />}
    </div>
  )
}

function ComparisonDetail({ page, headline }: { page: ComparisonArticle; headline: string }) {
  const location = useLocation()
  const evidence = pairEvidence(page)
  const reason = pairDescription(page)
  const excerpt = evidence?.scope === 'BODY' ? passageExcerpt(page.body, evidence) : null
  const text = excerpt?.text ?? evidence?.sentence.text ?? ''
  const chars = Array.from(text)
  const markerAt = excerpt?.marker ?? (() => {
    if (!evidence) return null
    return { start: evidence.marker.start_in_sentence, end: evidence.marker.end_in_sentence }
  })()
  return (
    <div className="animate-in mb-2.5 mt-0.5 rounded-xl bg-[var(--inset)] p-3.5 lg:p-4" data-testid="comparison-inline-detail">
      {headline && <p className="mb-2 text-xs font-semibold leading-5 text-[var(--ink)]">{headline}</p>}
      {text && (
        <p className="whitespace-pre-wrap text-[13px] leading-[23px] text-[var(--ink)]" data-testid="comparison-excerpt">
          {markerAt ? <>
            {chars.slice(0, markerAt.start).join('')}
            <mark className="bg-transparent font-semibold text-[var(--ink-diff)]">{chars.slice(markerAt.start, markerAt.end).join('')}</mark>
            {chars.slice(markerAt.end).join('')}
          </> : text}
        </p>
      )}
      {reason && <p className={cn('text-xs leading-[21px] text-[var(--muted)] lg:leading-5', text && 'mt-2.5')}>{reason}</p>}
      <p className="mt-3 line-clamp-2 text-[11px] leading-[18px] text-[var(--muted)]">{page.title}</p>
      <div className="mt-1.5 flex items-center gap-4">
        {evidence && (
          <Link
            to={`/articles/${page.article_id}`}
            state={comparisonArticleRouteState(location.pathname, location.search, page.article_id, evidence)}
            className="inline-flex min-h-11 flex-1 items-center gap-1 text-xs font-semibold text-[var(--ink)] hover:underline"
          >이 기사 읽기 <ChevronRight size={14} /></Link>
        )}
        <a href={page.original_url} target="_blank" rel="noreferrer"
          className="inline-flex min-h-11 items-center gap-1 text-xs text-[var(--muted)] hover:text-[var(--ink)]">
          원 기사 <ExternalLink size={13} />
        </a>
      </div>
    </div>
  )
}
