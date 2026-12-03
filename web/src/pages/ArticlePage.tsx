import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, ArrowRight, ArrowUpRight, ChevronLeft, ChevronRight, LoaderCircle, Sparkles } from 'lucide-react'
import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { AnalysisBadge } from '../components/AnalysisBadge'
import { AppShell } from '../components/AppShell'
import { SaveArticleButton } from '../components/SaveArticleButton'
import type { EconomicLens, EconomicView, Finding, FrameLens, IssueView, OutletRef, ViewCard } from '../lib/types'
import { api } from '../lib/api'
import { articleOrigin, comparisonArticleRouteState, comparisonFocus } from '../lib/navigation'
import { segmentText, sourceRange, validBodyFormatting, type HighlightRange } from '../lib/text'
import {
  categoryLabel,
  cn,
  economicStanceLabel,
  findingCategoryLabel,
  formatDate,
} from '../lib/utils'

const VIEW_SENTENCE = 'economic-sentence:'
const VIEW_PHRASE = 'economic-phrase:'

/** The article's view sentences, and inside each the phrase that carries the view. */
function economicRanges(lens: EconomicLens | null, scope: 'TITLE' | 'BODY'): HighlightRange[] {
  return (lens?.views ?? []).flatMap((view, index) => {
    if (view.sentence.scope !== scope) return []
    const sentence = { id: `${VIEW_SENTENCE}${index}`, start: view.sentence.start, end: view.sentence.end }
    const at = view.sentence.text.indexOf(view.phrase)
    if (at < 0) return [sentence]
    const start = view.sentence.start + Array.from(view.sentence.text.slice(0, at)).length
    return [sentence, { id: `${VIEW_PHRASE}${index}`, start, end: start + Array.from(view.phrase).length }]
  })
}

/** The sentence that shows the article's frame, underlined like an economic view sentence; only shown when the frame
 * box quotes it (an article without `front`). */
function frameRanges(lens: FrameLens | null, scope: 'TITLE' | 'BODY'): HighlightRange[] {
  if (!lens || lens.front || !lens.sentence || lens.sentence.scope !== scope) return []
  return [{ id: `${VIEW_SENTENCE}frame`, start: lens.sentence.start, end: lens.sentence.end }]
}

function HighlightedText({ text, findings, selectedId, onSelect, focus = null, economic = [], formatting, className }: {
  text: string
  findings: Finding[]
  selectedId: string | null
  onSelect: (id: string) => void
  focus?: { start: number; end: number } | null
  economic?: HighlightRange[]
  formatting?: unknown
  className?: string
}) {
  const formats = useMemo(() => validBodyFormatting(text, formatting), [text, formatting])
  const formatPrefix = '__body_format:'
  const focusId = '__comparison_context__'
  const focusRef = useRef<HTMLElement | null>(null)
  const segments = useMemo(() => segmentText(text, [
    ...findings.map(sourceRange),
    ...economic,
    ...formats.map((range) => ({ ...range, id: `${formatPrefix}${range.kind}` })),
    ...(focus ? [{ id: focusId, start: focus.start, end: focus.end }] : []),
  ]), [text, findings, economic, focus, formats])

  useEffect(() => {
    focusRef.current?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
  }, [text, focus?.start, focus?.end])

  return (
    <div className={cn('whitespace-pre-wrap', className)}>
      {segments.map((segment, index) => {
        const findingId = segment.findingIds.find((id) => id !== focusId && !id.startsWith('economic-') && !id.startsWith(formatPrefix))
        const bodyKind = segment.findingIds.find((id) => id.startsWith(formatPrefix))?.slice(formatPrefix.length)
        const bodyClass = bodyKind === 'SUMMARY' ? 'font-sans text-[15px] leading-7 font-semibold text-zinc-600'
          : bodyKind === 'CAPTION' ? 'font-sans text-xs leading-5 text-zinc-500' : undefined
        const inViewSentence = segment.findingIds.some((id) => id.startsWith(VIEW_SENTENCE))
        const inViewPhrase = segment.findingIds.some((id) => id.startsWith(VIEW_PHRASE))
        const economicClass = cn(
          inViewSentence && 'underline decoration-teal-500 decoration-1 underline-offset-[6px]',
          inViewPhrase && 'bg-teal-50 decoration-teal-700 decoration-2 font-semibold',
        )
        const isComparisonContext = segment.findingIds.includes(focusId)
        if (!findingId) return (
          <span
            key={index}
            data-body-kind={bodyKind}
            data-economic-view={inViewSentence ? (inViewPhrase ? 'phrase' : 'sentence') : undefined}
            ref={isComparisonContext ? (node) => { focusRef.current = node } : undefined}
            className={cn(bodyClass, economicClass, isComparisonContext && 'rounded-[2px] bg-violet-100 px-0.5 font-semibold ring-1 ring-violet-300')}
          >{segment.text}</span>
        )
        return (
          <button
            key={index}
            data-body-kind={bodyKind}
            ref={isComparisonContext ? (node) => { focusRef.current = node } : undefined}
            className={cn(
              'relative rounded-[2px] bg-amber-200/75 px-0.5 text-left text-inherit decoration-2 underline-offset-4 hover:bg-amber-300 focus:outline-none focus:ring-2 focus:ring-black',
              selectedId === findingId && 'bg-amber-300 underline',
              isComparisonContext && 'ring-2 ring-violet-400',
              bodyClass, economicClass,
            )}
            onClick={() => onSelect(findingId)}
          >
            {segment.text}<sup className="ml-0.5 text-[10px] font-black">★</sup>
          </button>
        )
      })}
    </div>
  )
}

function ViewLine({ view }: { view: EconomicView }) {
  return (
    <div className="flex flex-wrap items-baseline gap-x-2 gap-y-1 text-sm leading-6">
      <span className="font-serif font-bold">«{view.phrase}»</span>
      <span className="border border-teal-700/50 px-1.5 text-[11px] font-bold text-teal-900">
        {economicStanceLabel(view.stance, view.direction)}
      </span>
    </div>
  )
}

/** The event and this article's view of it, under the publisher line. */
function EconomicLensHeader({ lens }: { lens: EconomicLens }) {
  return (
    <section className="mb-7 border border-teal-700/40 bg-teal-50/40 px-4 py-3" aria-label="Economic lens">
      <p className="text-[11px] font-black uppercase tracking-[0.12em] text-teal-900">Economic lens</p>
      <dl className="mt-2 grid gap-x-4 gap-y-2 sm:grid-cols-[110px_minmax(0,1fr)]">
        <dt className="text-xs font-bold text-zinc-600">Event</dt>
        <dd className="text-sm font-bold">{lens.event}</dd>
        <dt className="text-xs font-bold text-zinc-600">This article</dt>
        <dd className="grid gap-1.5">
          {lens.views.length
            ? lens.views.map((view, index) => <ViewLine key={index} view={view} />)
            : <span className="text-sm text-zinc-500">No view could be read from this article.</span>}
        </dd>
      </dl>
    </section>
  )
}

/** The publisher's bundled logo (public/publishers, same files as the Android app); its name when there is none. */
function PublisherIcon({ name, code }: { name: string; code: string }) {
  const [failed, setFailed] = useState(!/^[a-z0-9_-]+$/.test(code))
  if (failed) return <span className="px-2 text-[11px] font-bold">{name}</span>
  return <img src={`/publishers/${code}.png`} alt="" className="h-full w-full object-contain p-0.5" onError={() => setFailed(true)} />
}

/** What this article focuses on about its event and how the other outlets lean, boxed like the economic lens. */
function ViewCardHeader({ card }: { card: ViewCard }) {
  return (
    <section className="mb-7 border border-teal-700/40 bg-teal-50/40 px-4 py-3" aria-label="이 기사의 시각">
      <p className="text-[11px] font-black tracking-[0.12em] text-teal-900">이 기사의 시각</p>
      <p className="mt-2 text-sm font-bold leading-6">{card.sentence}</p>
      {card.groups?.length ? (
        <div className="mt-3 grid gap-2.5">
          {card.groups.map((side) => (
            <div key={side.side}>
              <p className="text-xs font-black text-teal-900">{side.title}</p>
              {side.items.length === 0 && <p className="ml-2 mt-0.5 text-xs text-zinc-500">없음</p>}
              <ul className="mt-1 grid gap-1.5">
                {side.items.map((item) => (
                  <li key={item.label} className="ml-1 flex flex-wrap items-center gap-1.5 text-[13px] leading-5">
                    <span>• {item.label}</span>
                    {item.articles.map((article) => (
                      <Link key={article.article_id} to={`/articles/${article.article_id}`}
                        title={article.publisher.name} aria-label={`${article.publisher.name} 기사 열기`}
                        className="inline-flex h-6 min-w-6 items-center justify-center overflow-hidden rounded-full border border-zinc-300 bg-white hover:border-teal-700">
                        <PublisherIcon name={article.publisher.name} code={article.publisher.code} />
                      </Link>
                    ))}
                  </li>
                ))}
              </ul>
            </div>
          ))}
        </div>
      ) : card.others.length > 0 && (
        <p className="mt-1.5 text-xs leading-5 text-zinc-600">
          <span className="font-bold">다른 언론사</span>{' '}
          {card.others.map((group) => `${group.label} ${group.count}`).join(' · ')}
        </p>
      )}
    </section>
  )
}

function FrameChip({ frame, muted = false }: { frame: string; muted?: boolean }) {
  return (
    <span className={cn(
      'border px-1.5 text-[11px] font-bold',
      muted ? 'border-zinc-300 text-zinc-500' : 'border-teal-700/50 text-teal-900',
    )}>{frame}</span>
  )
}

/** What this article puts in front about the event: its own position, the voices it quotes (speaker and words), or
 * the fact its headline adds, in its own words. */
function FrontLine({ lens }: { lens: FrameLens }) {
  const front = lens.front
  if (!front) return lens.sentence ? <span className="font-serif font-bold">«{lens.sentence.text}»</span> : null
  if (front.kind === 'position') return <span className="font-bold">{front.label}</span>
  if (front.kind === 'fact') return <span className="font-serif font-bold">«{front.phrase}»</span>
  return (
    <span className="grid gap-0.5">
      {front.voices?.map((v) => (
        <span key={v.speaker}>
          <span className="text-xs font-bold text-zinc-600">{v.speaker}</span>{' '}
          <span className="font-serif font-bold">«{v.quote}»</span>
        </span>
      ))}
    </span>
  )
}

/** The event and what this article puts in front about it, under the publisher line (like the economic lens). */
function FrameLensHeader({ lens }: { lens: FrameLens }) {
  return (
    <section className="mb-7 border border-teal-700/40 bg-teal-50/40 px-4 py-3" aria-label="Frame">
      <p className="text-[11px] font-black uppercase tracking-[0.12em] text-teal-900">Frame</p>
      <dl className="mt-2 grid gap-x-4 gap-y-2 sm:grid-cols-[110px_minmax(0,1fr)]">
        <dt className="text-xs font-bold text-zinc-600">Event</dt>
        <dd className="text-sm font-bold">{lens.event}</dd>
        <dt className="text-xs font-bold text-zinc-600">This article</dt>
        <dd className="flex flex-wrap items-baseline gap-x-2 gap-y-1 text-sm leading-6">
          <FrontLine lens={lens} />
          <FrameChip frame={lens.frame} />
        </dd>
      </dl>
    </section>
  )
}

/** Outlets linked to their articles; an outlet whose position comes from words it quotes names the speaker. */
function OutletLinks({ outlets }: { outlets: (OutletRef & { voice?: string | null })[] }) {
  return (
    <span className="flex flex-wrap gap-x-3 gap-y-0.5">
      {outlets.map((o) => (
        <span key={o.article_id} className="text-xs">
          <Link to={`/articles/${o.article_id}`} className="font-bold text-zinc-700 underline-offset-4 hover:underline">
            {o.publisher.name}
          </Link>
          {o.voice && <span className="text-zinc-500"> ({o.voice})</span>}
        </span>
      ))}
    </span>
  )
}

/** One issue: each position with the outlets taking it (this article's position tagged), then the outlets that only
 * report the facts. */
function IssueBlock({ issue }: { issue: IssueView }) {
  return (
    <article className="grid gap-2.5 py-4">
      <h3 className="font-serif text-[15px] font-bold leading-6">{issue.question}</h3>
      <ul className="grid gap-2">
        {issue.positions.map((p) => (
          <li key={p.label} className="grid gap-0.5 border-l-2 border-zinc-300 pl-3 data-[own=true]:border-teal-700" data-own={p.is_own}>
            <span className="text-sm font-bold leading-5">
              {p.label}
              {p.is_own && <span className="ml-2 bg-teal-900 px-1.5 py-0.5 align-middle text-[10px] font-bold text-white">This article</span>}
            </span>
            {p.outlets.length > 0 && <OutletLinks outlets={p.outlets} />}
          </li>
        ))}
      </ul>
      {issue.fact_only_outlets.length > 0 && (
        <p className="flex flex-wrap items-baseline gap-2 text-xs text-zinc-500">
          Facts only: <OutletLinks outlets={issue.fact_only_outlets} />
        </p>
      )}
    </article>
  )
}

/** Issue by issue, how the outlets on the same event stand: only issues on which some outlet takes a position. Under
 * the economic lens's own outlet list it takes another title. */
function FrameOtherOutlets({ lens, title = 'How other outlets see this event' }: { lens: FrameLens; title?: string }) {
  const issues = lens.issues.filter((issue) => issue.positions.length > 0)
  if (!issues.length) return null
  return (
    <section className="mt-10 border-t-2 border-teal-700 pt-5" aria-label={title}>
      <h2 className="text-sm font-black text-teal-900">{title}</h2>
      <p className="mt-1 text-xs text-zinc-600">{lens.event}</p>
      <div className="mt-1 divide-y divide-zinc-200">
        {issues.map((issue) => <IssueBlock key={issue.question} issue={issue} />)}
      </div>
    </section>
  )
}

/** How the other outlets on the same event see it, each in its own words. */
function OtherOutlets({ lens }: { lens: EconomicLens }) {
  return (
    <section className="mt-10 border-t-2 border-teal-700 pt-5" aria-label="How other outlets see this event">
      <h2 className="text-sm font-black text-teal-900">How other outlets see this event</h2>
      <p className="mt-1 text-xs text-zinc-600">{lens.event}</p>
      {lens.others.length ? (
        <div className="mt-4 divide-y divide-zinc-200">
          {lens.others.map((outlet) => (
            <div key={outlet.article_id} className="grid gap-1.5 py-3">
              <Link to={`/articles/${outlet.article_id}`} className="text-sm font-black hover:underline">
                {outlet.publisher.name}
              </Link>
              {outlet.views.map((view, index) => <ViewLine key={index} view={view} />)}
            </div>
          ))}
        </div>
      ) : (
        <p className="mt-4 border-y border-zinc-300 py-4 text-sm text-zinc-500">No other outlet's view is available.</p>
      )}
    </section>
  )
}

function EvidenceQuote({ finding, page }: { finding: Finding; page: number }) {
  const location = useLocation()
  const article = finding.comparison_articles[page]
  if (!article) return null
  const evidence = article.evidence[0]
  const points = Array.from(evidence.sentence.text)
  const before = points.slice(0, evidence.marker.start_in_sentence).join('')
  const marker = points.slice(evidence.marker.start_in_sentence, evidence.marker.end_in_sentence).join('')
  const after = points.slice(evidence.marker.end_in_sentence).join('')

  return (
    <div>
      <div className="mb-4 border-b border-zinc-300 pb-4">
        <p className="text-xs text-zinc-500">{formatDate(article.published_at)}</p>
        <h4 className="mt-2 font-serif text-lg font-bold leading-6">{article.title}</h4>
        <div className="mt-4 flex flex-wrap items-center gap-2">
          <Link
            to={`/articles/${article.article_id}`}
            state={comparisonArticleRouteState(
              location.pathname,
              location.search,
              article.article_id,
              evidence,
            )}
            className="inline-flex min-h-10 items-center gap-2 border border-black bg-black px-4 py-2 text-xs font-bold text-white transition-colors hover:bg-white hover:text-black focus:outline-none focus:ring-2 focus:ring-black focus:ring-offset-2"
          >Read full article <ArrowRight size={14} /></Link>
          <a
            href={article.original_url}
            target="_blank"
            rel="noreferrer"
            className="inline-flex min-h-10 items-center gap-1 px-2 text-xs font-bold text-zinc-600 underline-offset-4 hover:text-black hover:underline focus:outline-none focus:ring-2 focus:ring-black"
          >Original <ArrowUpRight size={13} /></a>
        </div>
      </div>
      <blockquote className="border-l-2 border-black pl-4 text-[15px] leading-7 text-zinc-700">
        {before}<mark className="bg-zinc-200 px-0.5 font-semibold text-black">{marker}</mark>{after}
      </blockquote>
      <PairRationale summary={evidence.comparison_summary} />
    </div>
  )
}

/** The rubric labels a pair's stored summary may start with ("<label>: <reason>"), as the Android reader names them. */
const PAIR_CATEGORY_LABELS = [
  '보도 태도가 드러나는 표현', '발언을 규정하는 표현', '행위를 규정하는 표현', '정도를 강조하는 표현',
  '평가·감정이 담긴 표현', '한쪽의 명명이 반영된 표현', '확신·범주화가 드러나는 표현',
]

/** Whether the comparisons carry their own category and reason ("<label>: <reason>"). */
function hasPairRationales(finding: Finding) {
  return finding.comparison_articles.some((article) => article.evidence.some(
    (e) => PAIR_CATEGORY_LABELS.some((name) => e.comparison_summary.startsWith(`${name}:`))))
}

/** Why this pair was marked: its rubric label and the one-line reason written for this pair. */
function PairRationale({ summary }: { summary: string }) {
  const label = PAIR_CATEGORY_LABELS.find((name) => summary.startsWith(`${name}:`))
  const reason = label ? summary.slice(label.length + 1).trim() : ''
  if (!label || !reason) return null
  return (
    <div className="mt-4 border border-zinc-300 bg-zinc-50 px-3 py-2.5">
      <p className="text-[11px] font-black text-zinc-700">{label}</p>
      <p className="mt-1 text-sm leading-6 text-zinc-800">{reason}</p>
    </div>
  )
}

function FindingPanel({ finding }: { finding: Finding }) {
  const [page, setPage] = useState(0)
  const comparisons = finding.comparison_articles.length
  const overview = finding.comparison_overview.trim()
  const showFindingExplanation = comparisons === 0 || !overview || overview !== finding.explanation.trim()

  return (
    <div className="animate-in">
      <div className="border-b border-black pb-5">
        <p className="mb-3 text-[11px] font-black uppercase tracking-[0.12em] text-zinc-600">
          {finding.categories.map(findingCategoryLabel).join(' · ')}
        </p>
        <p className="font-serif text-xl font-bold leading-7">“{finding.source.marker.text}”</p>
        {showFindingExplanation && <p className="mt-3 text-sm leading-6 text-zinc-600">{finding.explanation}</p>}
      </div>
      <div className="py-5">
        <div className="mb-4 flex items-center justify-between">
          <h3 className="text-xs font-black uppercase tracking-[0.12em]">Compared coverage</h3>
          <span className="text-xs text-zinc-500">{comparisons} {comparisons === 1 ? 'source' : 'sources'}</span>
        </div>
        {overview && (
          <p className="mb-5 border border-zinc-300 bg-zinc-50 px-4 py-3 text-sm leading-6 text-zinc-700">
            {overview}
          </p>
        )}
        {comparisons > 1 && hasPairRationales(finding) && (
          <ul aria-label="Every outlet at a glance" className="mb-5 grid gap-1 border border-zinc-300 bg-zinc-50 p-2">
            {finding.comparison_articles.map((article, index) => {
              const evidence = article.evidence.find((e) => e.scope === 'BODY' && e.marker.text) ?? article.evidence[0]
              const label = PAIR_CATEGORY_LABELS.find((name) => evidence?.comparison_summary.startsWith(`${name}:`))
              return (
                <li key={article.article_id}>
                  <button
                    type="button"
                    onClick={() => setPage(index)}
                    className={cn('grid w-full grid-cols-[88px_minmax(0,1fr)_auto] items-center gap-2 px-2 py-1 text-left text-xs',
                      page === index ? 'bg-white ring-1 ring-black' : 'hover:bg-white')}
                  >
                    <span className="truncate font-bold">{article.publisher.name}</span>
                    <span className="truncate font-serif text-sm font-semibold">“{evidence?.marker.text}”</span>
                    {label && <span className="truncate text-[11px] text-zinc-500">{label}</span>}
                  </button>
                </li>
              )
            })}
          </ul>
        )}
        {comparisons > 0 && (
          <div role="tablist" aria-label="Comparison sources" className="mb-5 flex gap-5 overflow-x-auto border-b border-zinc-300">
            {finding.comparison_articles.map((article, index) => (
              <button
                key={article.article_id}
                type="button"
                role="tab"
                aria-selected={page === index}
                onClick={() => setPage(index)}
                className={cn(
                  '-mb-px shrink-0 border-b-2 px-0.5 pb-2 text-xs font-bold transition-colors',
                  page === index ? 'border-black text-black' : 'border-transparent text-zinc-500 hover:text-black',
                )}
              >
                {article.publisher.name}
              </button>
            ))}
          </div>
        )}
        {comparisons ? <EvidenceQuote finding={finding} page={page} /> : <p className="border-y border-zinc-300 py-5 text-sm text-zinc-500">No comparison available.</p>}
      </div>
    </div>
  )
}

export function ArticlePage() {
  const { id = '' } = useParams()
  const location = useLocation()
  const navigate = useNavigate()
  const { session } = useAuth()
  const token = session?.token
  const viewerId = session?.user.id ?? 'guest'
  const articleQuery = useQuery({ queryKey: ['article', viewerId, id], queryFn: () => api.article(token, id), enabled: Boolean(id) })
  const analysisQuery = useQuery({ queryKey: ['analysis', id], queryFn: () => api.analysis(token, id), enabled: Boolean(id) })
  const analysis = articleQuery.data?.content_hash
    && analysisQuery.data?.source_content_hash === articleQuery.data.content_hash
    ? analysisQuery.data : undefined
  const findings = analysis?.findings ?? []
  const economic = analysis?.economic ?? null
  // The issue view at the bottom shows for every category; an economy article keeps the economic lens at the top
  // instead of the frame box.
  const frame = analysis?.frame ?? null
  // A politics or society article with a view card shows it at the top in place of the frame box.
  const viewCard = economic ? null : analysis?.view_card ?? null
  const frameHeader = economic || viewCard ? null : frame
  const titleEconomic = useMemo(() => [...economicRanges(economic, 'TITLE'), ...frameRanges(frameHeader, 'TITLE')], [economic, frameHeader])
  const bodyEconomic = useMemo(() => [...economicRanges(economic, 'BODY'), ...frameRanges(frameHeader, 'BODY')], [economic, frameHeader])
  const [selectedId, setSelectedId] = useState<string | null>(null)
  const focus = comparisonFocus(location.state, id)

  const selectedFinding = findings.find((finding) => finding.id === selectedId) ?? findings[0]
  const selectedIndex = selectedFinding ? findings.findIndex((finding) => finding.id === selectedFinding.id) : -1
  const titleFindings = findings.filter((finding) => finding.source.scope === 'TITLE')
  const bodyFindings = findings.filter((finding) => finding.source.scope === 'BODY')

  if (articleQuery.isLoading) {
    return <AppShell><div className="flex min-h-[70vh] items-center justify-center gap-2 text-sm text-zinc-500"><LoaderCircle className="animate-spin" size={18} /> Loading the article…</div></AppShell>
  }
  if (!articleQuery.data || articleQuery.isError) {
    return <AppShell><div className="mx-auto max-w-3xl px-6 py-24 text-center"><h1 className="font-serif text-3xl font-black">This article is unavailable.</h1><Link to="/" className="mt-6 inline-block font-bold underline">Return to the feed</Link></div></AppShell>
  }
  const article = articleQuery.data
  const origin = articleOrigin(location.state)
  const backLabel = origin === '/saved'
    ? 'Back to saved articles'
    : origin?.startsWith('/articles/')
      ? 'Back to source article'
    : `Back to ${categoryLabel(article.category)}`
  const goBack = () => {
    if (origin) navigate(-1)
    else navigate(`/?category=${article.category}`, { replace: true })
  }

  return (
    <AppShell>
      <main>
        <div className="mx-auto max-w-[1440px] px-5 sm:px-8">
          <div className="border-b border-zinc-300 py-5">
            <button type="button" onClick={goBack} className="inline-flex items-center gap-2 text-sm font-bold"><ArrowLeft size={16} /> {backLabel}</button>
          </div>
          <div className="grid lg:grid-cols-[minmax(0,1fr)_380px] xl:grid-cols-[minmax(0,1fr)_430px]">
            <article className="min-w-0 py-9 lg:border-r lg:border-zinc-300 lg:py-14 lg:pr-12 xl:pr-20">
              <header className="border-b-2 border-black pb-9">
                {focus && (
                  <div className="mb-6 flex items-start gap-3 border-l-2 border-violet-400 bg-violet-50 px-3 py-2.5 text-xs leading-5 text-zinc-700">
                    <strong className="shrink-0 text-violet-900">Opened from comparison</strong>
                    <span>The referenced passage is highlighted in this article.</span>
                  </div>
                )}
                <div className="mb-6 flex flex-wrap items-center gap-3 text-xs">
                  <strong className="text-sm">{article.publisher.name}</strong>
                  <span className="text-zinc-500">{categoryLabel(article.category)}</span>
                  <span className="text-zinc-500">{formatDate(article.published_at, true)}</span>
                  <AnalysisBadge state={article.analysis_state} />
                </div>
                {economic && <EconomicLensHeader lens={economic} />}
                {frameHeader && <FrameLensHeader lens={frameHeader} />}
                {viewCard && <ViewCardHeader card={viewCard} />}
                <HighlightedText
                  text={article.title}
                  findings={titleFindings}
                  selectedId={selectedFinding?.id ?? null}
                  onSelect={setSelectedId}
                  economic={titleEconomic}
                  focus={focus?.scope === 'TITLE' ? { start: focus.start, end: focus.end } : null}
                  className="font-serif text-[clamp(2.5rem,5vw,5.6rem)] font-black leading-[1.03] tracking-[-0.06em]"
                />
                <div className="mt-7 flex items-center justify-end gap-3">
                  <SaveArticleButton articleId={article.id} isSaved={article.is_saved} />
                  <a href={article.original_url} target="_blank" rel="noreferrer" className="flex shrink-0 items-center gap-1 text-xs font-bold">View original <ArrowUpRight size={14} /></a>
                </div>
              </header>
              <HighlightedText
                text={article.body}
                formatting={article.body_formatting}
                findings={bodyFindings}
                selectedId={selectedFinding?.id ?? null}
                onSelect={setSelectedId}
                economic={bodyEconomic}
                focus={focus?.scope === 'BODY' ? { start: focus.start, end: focus.end } : null}
                className="article-body py-10"
              />
            </article>

            <aside className="border-t border-black py-8 lg:border-t-0 lg:py-14 lg:pl-8 xl:pl-10">
              <div className="sticky top-24">
                <div className="mb-6 flex items-center justify-between border-b-2 border-black pb-4">
                  <div className="flex items-center gap-2"><Sparkles size={17} /><h2 className="text-sm font-black">FrameLESS Analysis</h2></div>
                  <span className="text-xs text-zinc-500">{findings.length} {findings.length === 1 ? 'finding' : 'findings'}</span>
                </div>
                {analysisQuery.isLoading && <div className="flex items-center gap-2 py-8 text-sm text-zinc-500"><LoaderCircle className="animate-spin" size={16} /> Loading the analysis…</div>}
                {analysisQuery.isError && <p className="py-6 text-sm text-red-700">The analysis could not be loaded.</p>}
                {analysisQuery.data && !analysis && <p className="py-6 text-sm text-zinc-500">Analysis for this version is unavailable.</p>}
                {selectedFinding ? (
                  <>
                    <div className="mb-5 flex items-center justify-between border-b border-zinc-300 pb-4">
                      <p className="text-xs font-bold text-zinc-600">Finding {selectedIndex + 1} of {findings.length}</p>
                      {findings.length > 1 && (
                        <div className="flex items-center gap-1">
                          <button
                            type="button"
                            className="grid size-8 place-items-center rounded-full hover:bg-zinc-100 disabled:opacity-25"
                            disabled={selectedIndex === 0}
                            onClick={() => setSelectedId(findings[selectedIndex - 1].id)}
                            aria-label="Previous finding"
                          ><ChevronLeft size={17} /></button>
                          <button
                            type="button"
                            className="grid size-8 place-items-center rounded-full hover:bg-zinc-100 disabled:opacity-25"
                            disabled={selectedIndex === findings.length - 1}
                            onClick={() => setSelectedId(findings[selectedIndex + 1].id)}
                            aria-label="Next finding"
                          ><ChevronRight size={17} /></button>
                        </div>
                      )}
                    </div>
                    <FindingPanel key={selectedFinding.id} finding={selectedFinding} />
                  </>
                ) : !analysisQuery.isLoading && !analysisQuery.isError && (!analysisQuery.data || analysis) && (
                  <div className="border-y border-zinc-300 py-8">
                    <p className="font-serif text-xl font-bold">
                      {focus ? 'No standalone findings for this article.' : 'No findings are available yet.'}
                    </p>
                    {focus && (
                      <p className="mt-3 text-sm leading-6 text-zinc-600">
                        The passage opened from compared coverage remains highlighted in the article.
                      </p>
                    )}
                  </div>
                )}
                {economic && <OtherOutlets lens={economic} />}
                {frame && <FrameOtherOutlets lens={frame} title={economic ? 'Issue by issue across outlets' : undefined} />}
              </div>
            </aside>
          </div>
        </div>
      </main>
    </AppShell>
  )
}
