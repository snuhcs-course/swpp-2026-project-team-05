import { useQuery } from '@tanstack/react-query'
import { ArrowLeft, ChevronDown, ChevronLeft, ChevronRight, ExternalLink, LoaderCircle, X } from 'lucide-react'
import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { AnalysisBadge } from '../components/AnalysisBadge'
import { AppShell } from '../components/AppShell'
import { ArticleReactionSection } from '../components/ArticleReactionSection'
import { CoachMark } from '../components/CoachMark'
import { ComparisonPanel } from '../components/ComparisonPanel'
import { PublisherLogo } from '../components/PublisherLogo'
import { SaveArticleButton } from '../components/SaveArticleButton'
import { useQualifiedRead } from '../hooks/useQualifiedRead'
import type { Analysis, EconomicLens, Finding, FrameLens, IssueView, OutletRef, ViewCard } from '../lib/types'
import { api } from '../lib/api'
import { articleOrigin, comparisonFocus } from '../lib/navigation'
import { getPreferences, setPreferences, usePreferences } from '../lib/preferences'
import { segmentText, sourceRange, validBodyFormatting, type HighlightRange } from '../lib/text'
import { categoryLabel, cn, economicStanceLabel, findingCategoryLabel, formatDate } from '../lib/utils'

/** Below Tailwind's lg breakpoint the comparison sits under the article, so a tap opens it as a sheet instead. */
function isNarrow() {
  return typeof window.matchMedia === 'function' && window.matchMedia('(max-width: 1023.98px)').matches
}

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
        const bodyClass = bodyKind === 'SUMMARY' ? 'font-sans text-[14px] leading-[22px] font-semibold text-[var(--ink2)] md:text-[15px] md:leading-7'
          : bodyKind === 'CAPTION' ? 'font-sans text-[13px] leading-5 text-[var(--muted)] md:text-xs' : undefined
        const inViewSentence = segment.findingIds.some((id) => id.startsWith(VIEW_SENTENCE))
        const inViewPhrase = segment.findingIds.some((id) => id.startsWith(VIEW_PHRASE))
        const economicClass = cn(
          inViewSentence && 'underline decoration-[var(--ink-same)]/50 decoration-1 underline-offset-[6px]',
          inViewPhrase && 'bg-[var(--economic-phrase)] font-semibold',
        )
        const isComparisonContext = segment.findingIds.includes(focusId)
        const contextClass = 'rounded-[3px] bg-[var(--marker-context)] font-semibold text-[var(--ink-diff)] underline'
        if (!findingId) return (
          <span
            key={index}
            data-body-kind={bodyKind}
            data-economic-view={inViewSentence ? (inViewPhrase ? 'phrase' : 'sentence') : undefined}
            data-comparison-context={isComparisonContext || undefined}
            ref={isComparisonContext ? (node) => { focusRef.current = node } : undefined}
            className={cn(bodyClass, economicClass, isComparisonContext && contextClass)}
          >{segment.text}</span>
        )
        const selected = selectedId === findingId
        return (
          <button
            key={index}
            type="button"
            data-body-kind={bodyKind}
            data-finding-id={findingId}
            aria-pressed={selected}
            ref={isComparisonContext ? (node) => { focusRef.current = node } : undefined}
            className={cn(
              'cursor-pointer rounded-[3px] bg-[var(--marker)] font-semibold underline md:px-0.5 md:font-normal md:no-underline text-left text-inherit transition-colors hover:bg-[var(--marker-selected)] focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ink-diff)]',
              selected && 'bg-[var(--marker-selected)] shadow-[inset_0_-2px_0_var(--ink-diff)]',
              isComparisonContext && contextClass,
              bodyClass, economicClass,
            )}
            onClick={() => onSelect(findingId)}
          >{segment.text}</button>
        )
      })}
    </div>
  )
}

function Chip({ children, tone = 'same' }: { children: string; tone?: 'same' | 'muted' }) {
  return (
    <span className={cn(
      'inline-flex shrink-0 items-center rounded-full px-2 py-0.5 text-[11px] font-semibold',
      tone === 'same' ? 'bg-[var(--tint-same)] text-[var(--ink-same)]' : 'bg-[var(--inset)] text-[var(--muted)]',
    )}>{children}</span>
  )
}

const POSITION_LABELS: Record<string, string> = { FAVOR: '찬성', AGAINST: '반대', CONCERN: '우려', OPTIMISM: '기대' }

/** The event and this article's view of it (android EconomicLensCard). */
function EconomicLensCard({ lens, nested = false }: { lens: EconomicLens; nested?: boolean }) {
  const position = lens.position
  return (
    <section
      aria-label="경제 관점"
      className={cn('rounded-2xl bg-[var(--tint-same)]/45 px-5 py-4', !nested && 'mb-8')}
    >
      <p className="text-[11px] font-bold text-[var(--ink-same)] md:font-semibold">경제 관점</p>
      <dl className="mt-2.5 grid grid-cols-[88px_minmax(0,1fr)] gap-x-4 gap-y-2.5">
        <dt className="text-[11px] text-[var(--muted)] md:text-xs">사건</dt>
        <dd className="text-sm font-bold leading-5 md:font-semibold md:leading-6">{lens.event}</dd>
        <dt className="text-xs text-[var(--muted)]">이 기사의 시각</dt>
        <dd className="grid gap-1.5 text-sm leading-6">
          {position?.summary ? (
            <span className="flex flex-wrap items-baseline gap-2">
              <Chip>{POSITION_LABELS[position.stance] ?? '중립'}</Chip>
              <span>{position.summary}</span>
            </span>
          ) : lens.views.length ? lens.views.map((view, index) => (
            <span key={index} className="flex flex-wrap items-baseline gap-2">
              <span className="font-serif text-[15px] font-bold leading-[22px] md:font-sans md:text-sm md:font-semibold md:leading-6">“{view.phrase}”</span>
              <Chip>{economicStanceLabel(view.stance, view.direction)}</Chip>
            </span>
          )) : <span className="text-[var(--muted)]">이 기사에서는 시각을 읽어내지 못했어요.</span>}
        </dd>
      </dl>
    </section>
  )
}

/** What this article focuses on about its event; a disclosure lists how the other outlets lean (android
 * EditorialViewCard). An economy article's lens sits inside it. */
function EditorialViewCard({ card, economic }: { card: ViewCard; economic: EconomicLens | null }) {
  const [open, setOpen] = useState(false)
  const outlets = useMemo(() => {
    const seen = new Map<string, OutletRef>()
    for (const side of card.groups ?? []) for (const item of side.items) for (const a of item.articles) seen.set(a.article_id, a)
    return [...seen.values()]
  }, [card.groups])
  const expandable = outlets.length > 0 || Boolean(economic)
  return (
    <section aria-label="이 기사의 시각" className="mb-8 border-y border-[var(--line)] bg-[var(--card)] py-[17px] md:rounded-2xl md:border-x md:px-5 md:py-4">
      <p className="text-[11px] font-medium leading-4 text-[var(--muted)] md:font-normal">이 기사의 시각</p>
      <p className="mt-[7px] text-base font-medium leading-[26px] md:mt-1.5 md:leading-7">{card.sentence}</p>
      {expandable && (
        <button
          type="button"
          aria-expanded={open}
          onClick={() => setOpen(!open)}
          className="mt-3 flex w-full items-center gap-2 border-t border-[var(--line)]/70 pt-3 text-left text-xs text-[var(--muted)] hover:text-[var(--ink)]"
        >
          {outlets.length > 0 ? <>
            <span className="flex -space-x-1.5">
              {outlets.slice(0, 3).map((o) => <PublisherLogo key={o.article_id} publisher={o.publisher} size={20} className="ring-2 ring-[var(--card)]" />)}
            </span>
            <span className="flex-1">다른 보도 {outlets.length}곳</span>
          </> : <span className="flex-1">경제 관점 보기</span>}
          <ChevronDown size={15} className={cn('transition-transform', open && 'rotate-180')} />
        </button>
      )}
      {!card.groups?.length && card.others.length > 0 && (
        <p className="mt-2 text-xs leading-5 text-[var(--muted)]">
          다른 언론사 {card.others.map((group) => `${group.label} ${group.count}`).join(' · ')}
        </p>
      )}
      {open && (
        <div className="animate-in mt-4 grid gap-5">
          {card.groups?.map((side) => {
            const count = new Set(side.items.flatMap((item) => item.articles.map((a) => a.article_id))).size
            return (
              <div key={side.side}>
                <div className="mb-2 flex items-center gap-2">
                  <p className="flex-1 text-[11px] font-semibold leading-[17px] md:text-xs md:leading-4">{side.title}</p>
                  <span className="text-[11px] text-[var(--muted)]">{count}곳</span>
                </div>
                {side.items.length === 0 && <p className="text-xs text-[var(--muted)]">없음</p>}
                <ul className="grid gap-2.5">
                  {side.items.map((item) => (
                    <li key={item.label} className="grid gap-1.5">
                      <span className="text-[13px] leading-5">{item.label}</span>
                      <span className="flex flex-wrap gap-1.5">
                        {item.articles.map((a) => (
                          <Link key={a.article_id} to={`/articles/${a.article_id}`}
                            title={a.publisher.name} aria-label={`${a.publisher.name} 기사 열기`}
                            className="rounded-lg hover:ring-2 hover:ring-[var(--ink-diff)]/40">
                            <PublisherLogo publisher={a.publisher} size={32} />
                          </Link>
                        ))}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            )
          })}
          {economic && <EconomicLensCard lens={economic} nested />}
        </div>
      )}
    </section>
  )
}

/** What this article puts in front about the event: its own position, the voices it quotes (speaker and words), or
 * the fact its headline adds, in its own words. */
function FrontLine({ lens }: { lens: FrameLens }) {
  const front = lens.front
  if (!front) return lens.sentence ? <span className="font-semibold">“{lens.sentence.text}”</span> : null
  if (front.kind === 'position') return <span className="font-semibold">{front.label}</span>
  if (front.kind === 'fact') return <span className="font-semibold">“{front.phrase}”</span>
  return (
    <span className="grid gap-0.5">
      {front.voices?.map((v) => (
        <span key={v.speaker}>
          <span className="text-xs text-[var(--muted)]">{v.speaker}</span>{' '}
          <span className="font-semibold">“{v.quote}”</span>
        </span>
      ))}
    </span>
  )
}

/** The event and what this article puts in front about it. */
function FrameLensCard({ lens }: { lens: FrameLens }) {
  return (
    <section aria-label="프레임" className="mb-8 rounded-2xl border border-[var(--line)] px-5 py-4">
      <p className="text-[11px] text-[var(--muted)]">프레임</p>
      <dl className="mt-2.5 grid grid-cols-[88px_minmax(0,1fr)] gap-x-4 gap-y-2.5">
        <dt className="text-xs text-[var(--muted)]">사건</dt>
        <dd className="text-sm font-semibold leading-6">{lens.event}</dd>
        <dt className="text-xs text-[var(--muted)]">이 기사</dt>
        <dd className="flex flex-wrap items-baseline gap-2 text-sm leading-6">
          <FrontLine lens={lens} />
          <Chip>{lens.frame}</Chip>
        </dd>
      </dl>
    </section>
  )
}

/** Outlets linked to their articles; an outlet whose position comes from words it quotes names the speaker. */
function OutletLinks({ outlets }: { outlets: (OutletRef & { voice?: string | null })[] }) {
  return (
    <span className="flex flex-wrap gap-x-3 gap-y-1">
      {outlets.map((o) => (
        <span key={o.article_id} className="inline-flex items-center gap-1.5 text-xs">
          <PublisherLogo publisher={o.publisher} size={18} />
          <Link to={`/articles/${o.article_id}`} className="font-medium text-[var(--ink2)] underline-offset-4 hover:underline">
            {o.publisher.name}
          </Link>
          {o.voice && <span className="text-[var(--muted)]">({o.voice})</span>}
        </span>
      ))}
    </span>
  )
}

/** One issue: each position with the outlets taking it (this article's position tagged), then the outlets that only
 * report the facts. */
function IssueBlock({ issue }: { issue: IssueView }) {
  return (
    <article className="grid gap-3 py-5">
      <h3 className="text-[15px] font-semibold leading-6">{issue.question}</h3>
      <ul className="grid gap-2.5">
        {issue.positions.map((p) => (
          <li key={p.label} className={cn('grid gap-1 border-l-2 pl-3', p.is_own ? 'border-[var(--ink-diff)]' : 'border-[var(--line)]')}>
            <span className="text-sm leading-5">
              {p.label}
              {p.is_own && <span className="ml-2 rounded-full bg-[var(--tint-diff)] px-2 py-0.5 align-middle text-[10px] font-semibold text-[var(--ink-diff)]">이 기사</span>}
            </span>
            {p.outlets.length > 0 && <OutletLinks outlets={p.outlets} />}
          </li>
        ))}
      </ul>
      {issue.fact_only_outlets.length > 0 && (
        <p className="flex flex-wrap items-center gap-2 text-xs text-[var(--muted)]">
          사실만 전함 <OutletLinks outlets={issue.fact_only_outlets} />
        </p>
      )}
    </article>
  )
}

/** Issue by issue, how the outlets on the same event stand: only issues on which some outlet takes a position. */
function FrameOtherOutlets({ lens, title = '다른 언론은 이 사건을 어떻게 볼까' }: { lens: FrameLens; title?: string }) {
  const issues = lens.issues.filter((issue) => issue.positions.length > 0)
  if (!issues.length) return null
  return (
    <section className="mt-12 border-t border-[var(--line)] pt-6" aria-label={title}>
      <h2 className="text-base font-semibold">{title}</h2>
      <p className="mt-1 text-xs text-[var(--muted)]">{lens.event}</p>
      <div className="mt-1 divide-y divide-[var(--line)]/70">
        {issues.map((issue) => <IssueBlock key={issue.question} issue={issue} />)}
      </div>
    </section>
  )
}

/** The reader's analysis status line (android AnalysisNotice); null when the findings speak for themselves. */
function analysisNotice({ loading, failed, stale, analysis, fromComparison }: {
  loading: boolean; failed: boolean; stale: boolean; analysis?: Analysis; fromComparison: boolean
}): string | null {
  if (loading) return '저장된 표현 분석을 불러오는 중이에요. 기사는 그대로 읽을 수 있어요.'
  if (failed) return '표현 분석을 불러오지 못했어요. 기사는 그대로 읽을 수 있어요.'
  if (stale || !analysis) return '아직 표시할 표현 분석이 없어요.'
  if (analysis.findings.length) return analysis.state === 'PARTIAL' ? '검토가 끝난 표현만 표시하고 있어요.' : null
  if (analysis.state === 'READY' || analysis.state === 'PARTIAL') {
    return fromComparison ? '이 기사의 별도 표현 분석은 없어요.' : '분석은 완료되었지만 현재 표시할 표현 특징을 확인하지 못했어요.'
  }
  return '아직 표시할 표현 분석이 없어요.'
}

/** The first-article coach's steps, in order (android ReaderCoachStep). */
type CoachStep = 'TAP_FINDING' | 'ANNOTATION_DOCK' | 'COMPARISON'

function findingSelector(id: string) {
  return `[data-finding-id="${id.replace(/["\\]/g, '\\$&')}"]`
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
  const findings = useMemo(() => analysis?.findings ?? [], [analysis])
  // An article with a view card (any category) shows it at the top; an economy article's lens then sits inside the
  // card, and one without a card keeps the lens on its own.
  const viewCard = analysis?.view_card ?? null
  const economic = viewCard ? null : analysis?.economic ?? null
  // The issue view at the bottom shows for every category.
  const frame = analysis?.frame ?? null
  const frameHeader = economic || viewCard ? null : frame
  const titleEconomic = useMemo(() => [...economicRanges(economic, 'TITLE'), ...frameRanges(frameHeader, 'TITLE')], [economic, frameHeader])
  const bodyEconomic = useMemo(() => [...economicRanges(economic, 'BODY'), ...frameRanges(frameHeader, 'BODY')], [economic, frameHeader])
  const [selectedId, setSelectedId] = useState<string | null>(null)
  // On a phone the comparison opens as a bottom sheet over the article (android annotation dock).
  // Kept per article, so opening another article from the sheet starts with it closed.
  const [sheetFor, setSheetFor] = useState<string | null>(null)
  const sheetOpen = sheetFor === id
  const setSheetOpen = (open: boolean) => setSheetFor(open ? id : null)
  const selectFinding = (findingId: string) => {
    setSelectedId(findingId)
    if (isNarrow()) setSheetOpen(true)
  }
  const [showMarks, setShowMarks] = useState(() => getPreferences().analysisDefault)
  const focus = comparisonFocus(location.state, id)

  const selectedFinding = findings.find((finding) => finding.id === selectedId) ?? findings[0]
  const selectedIndex = selectedFinding ? findings.findIndex((finding) => finding.id === selectedFinding.id) : -1
  const shown = showMarks ? findings : []
  const titleFindings = shown.filter((finding) => finding.source.scope === 'TITLE')
  const bodyFindings = shown.filter((finding) => finding.source.scope === 'BODY')

  /** Selects a finding from the rail and brings its highlight into view. */
  const go = (index: number) => {
    const next = findings[index]
    if (!next) return
    setSelectedId(next.id)
    document.querySelector(`[data-finding-id="${CSS.escape(next.id)}"]`)?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
  }

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      const target = event.target as HTMLElement | null
      if (target?.closest('input, textarea, [contenteditable="true"]')) return
      if (event.key !== 'ArrowLeft' && event.key !== 'ArrowRight') return
      if (selectedIndex < 0) return
      event.preventDefault()
      const index = selectedIndex + (event.key === 'ArrowRight' ? 1 : -1)
      const next = findings[index]
      if (!next) return
      setSelectedId(next.id)
      document.querySelector(`[data-finding-id="${CSS.escape(next.id)}"]`)?.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [findings, selectedIndex])

  useQualifiedRead(articleQuery.data?.id, token)

  // The first-article coach (android TutorialViewModel): starts on an article with highlights to show, once the
  // onboarding is done; skipping, closing or finishing it at any step marks it seen.
  const preferences = usePreferences()
  const coachFinding = showMarks && !focus ? titleFindings[0] ?? bodyFindings[0] : undefined
  const [coach, setCoach] = useState<{ articleId: string; step: CoachStep }>({ articleId: '', step: 'TAP_FINDING' })
  const coachStep: CoachStep | null = coachFinding && preferences.onboardingSeen && !preferences.readerCoachSeen
    ? coach.articleId === id ? coach.step : 'TAP_FINDING'
    : null
  const finishCoach = useCallback(() => setPreferences({ readerCoachSeen: true }), [])
  const openCoachFinding = () => {
    if (!coachFinding) return
    selectFinding(coachFinding.id)
    setCoach({ articleId: id, step: 'ANNOTATION_DOCK' })
  }

  if (articleQuery.isLoading) {
    return <AppShell><div className="flex min-h-[70vh] items-center justify-center gap-2 text-sm text-[var(--muted)]"><LoaderCircle className="animate-spin" size={18} /> 기사를 불러오는 중이에요…</div></AppShell>
  }
  if (!articleQuery.data || articleQuery.isError) {
    return <AppShell><div className="mx-auto max-w-3xl px-6 py-24 text-center"><h1 className="text-2xl font-semibold">기사를 찾을 수 없어요.</h1><Link to="/" className="mt-6 inline-block text-sm font-medium underline">피드로 돌아가기</Link></div></AppShell>
  }
  const article = articleQuery.data
  const origin = articleOrigin(location.state)
  const backLabel = origin === '/saved'
    ? '저장한 기사로'
    : origin?.startsWith('/articles/')
      ? '원래 기사로'
      : origin ? '뉴스로' : `${categoryLabel(article.category)} 뉴스로`
  const goBack = () => {
    if (origin) navigate(-1)
    else navigate(`/?category=${article.category}`, { replace: true })
  }
  const notice = analysisNotice({
    loading: analysisQuery.isLoading,
    failed: analysisQuery.isError,
    stale: Boolean(analysisQuery.data) && !analysis,
    analysis,
    fromComparison: Boolean(focus),
  })

  return (
    <AppShell>
      <main className="mx-auto max-w-[1200px] px-[22px] sm:px-8">
        <div className="grid gap-x-14 lg:grid-cols-[minmax(0,1fr)_400px]">
          <article className="min-w-0 py-5 sm:py-8 lg:py-10">
            <button type="button" onClick={goBack} className="mb-5 inline-flex sm:mb-8 items-center gap-1.5 text-sm text-[var(--muted)] hover:text-[var(--ink)]">
              <ArrowLeft size={16} /> {backLabel}
            </button>
            <div className="mx-auto max-w-[680px]">
              <header className="mb-8">
                {focus && (
                  <p className="mb-5 rounded-xl bg-[var(--tint-diff)]/60 px-4 py-2.5 text-xs leading-5 text-[var(--ink-diff)]">
                    비교에서 연 기사예요. 비교한 문장을 본문에 표시했어요.
                  </p>
                )}
                <div className="mb-2.5 flex flex-wrap items-center gap-x-1.5 gap-y-2 text-[11px] text-[var(--muted)] md:mb-4 md:gap-2 md:text-xs">
                  <PublisherLogo publisher={article.publisher} size={22} className="max-md:hidden" />
                  <span className="md:font-semibold md:text-[var(--ink)]">{article.publisher.name}</span>
                  <span>·</span>
                  <span>{formatDate(article.published_at, true)}</span>
                  <span>·</span>
                  <span>{categoryLabel(article.category)}</span>
                  <AnalysisBadge state={article.analysis_state} />
                </div>
                <HighlightedText
                  text={article.title}
                  findings={titleFindings}
                  selectedId={selectedFinding?.id ?? null}
                  onSelect={selectFinding}
                  economic={titleEconomic}
                  focus={focus?.scope === 'TITLE' ? { start: focus.start, end: focus.end } : null}
                  className="text-[26px] font-bold leading-[34px] md:font-serif md:text-[clamp(1.5rem,2.6vw,2.25rem)] md:leading-[1.3] md:tracking-[-0.02em]"
                />
                <div className="mt-5 flex items-center gap-3 border-b border-[var(--line)] pb-5">
                  <SaveArticleButton articleId={article.id} isSaved={article.is_saved} />
                  <a href={article.original_url} target="_blank" rel="noreferrer"
                    className="inline-flex items-center gap-1 text-xs text-[var(--muted)] hover:text-[var(--ink)]">
                    원 기사 바로가기 <ExternalLink size={13} />
                  </a>
                  {findings.length > 0 && (
                    <button
                      type="button"
                      aria-pressed={showMarks}
                      onClick={() => setShowMarks(!showMarks)}
                      className="ml-auto inline-flex items-center gap-2 text-[11px] font-medium text-[var(--muted)] hover:text-[var(--ink)] md:text-xs md:font-normal"
                    >
                      표현 분석
                      <span className={cn('relative h-[26px] w-[43px] rounded-full transition-colors md:h-5 md:w-9', showMarks ? 'bg-[var(--ink-diff)]' : 'bg-[var(--line)]')}>
                        <span className={cn('absolute top-[3px] size-5 rounded-full bg-white transition-all md:top-0.5 md:size-4', showMarks ? 'left-[20px] md:left-[18px]' : 'left-[3px] md:left-0.5')} />
                      </span>
                    </button>
                  )}
                </div>
              </header>
              {viewCard && <EditorialViewCard card={viewCard} economic={analysis?.economic ?? null} />}
              {economic && <EconomicLensCard lens={economic} />}
              {frameHeader && <FrameLensCard lens={frameHeader} />}
              <HighlightedText
                text={article.body}
                formatting={article.body_formatting}
                findings={bodyFindings}
                selectedId={selectedFinding?.id ?? null}
                onSelect={selectFinding}
                economic={bodyEconomic}
                focus={focus?.scope === 'BODY' ? { start: focus.start, end: focus.end } : null}
                className="article-body"
              />
              <ArticleReactionSection articleId={article.id} token={token} viewerId={viewerId} />
              {frame &&<FrameOtherOutlets lens={frame} title={economic ? '쟁점별로 본 다른 보도' : undefined} />}
            </div>
          </article>

          {sheetOpen && <div className="fixed inset-0 z-40 bg-black/30 lg:hidden" onClick={() => setSheetOpen(false)} aria-hidden />}
          <aside
            className={cn(
              'border-t border-[var(--line)] py-8 lg:border-t-0 lg:py-10',
              sheetOpen && 'sheet-in max-lg:fixed max-lg:inset-x-0 max-lg:bottom-0 max-lg:z-50 max-lg:max-h-[75vh] max-lg:overflow-y-auto max-lg:rounded-t-2xl max-lg:border-x-0 max-lg:bg-[var(--card)] max-lg:px-5 max-lg:pb-[calc(1.5rem+env(safe-area-inset-bottom))] max-lg:pt-2 max-lg:shadow-2xl',
            )}
            aria-label="다른 보도와 비교"
          >
            {sheetOpen && <div className="mx-auto mb-3 h-1 w-10 rounded-full bg-[var(--line)] lg:hidden" aria-hidden />}
            <div data-coach="comparison" className="lg:sticky lg:top-24 lg:max-h-[calc(100vh-7rem)] lg:overflow-y-auto lg:rounded-2xl lg:border lg:border-[var(--line)] lg:bg-[var(--card)] lg:px-5 lg:py-5">
              <div className="mb-4 flex items-center gap-2">
                <h2 className="flex-1 text-xl font-semibold leading-7 lg:text-base lg:leading-6">다른 보도와 비교</h2>
                {findings.length > 0 && selectedFinding && <>
                  <span className="text-xs tabular-nums text-[var(--muted)]">표현 {selectedIndex + 1} / {findings.length}</span>
                  <button
                    type="button"
                    className="grid size-8 place-items-center rounded-full text-[var(--muted)] hover:bg-[var(--inset)] hover:text-[var(--ink)] disabled:opacity-30"
                    disabled={selectedIndex <= 0}
                    onClick={() => go(selectedIndex - 1)}
                    aria-label="이전 표현"
                  ><ChevronLeft size={17} /></button>
                  <button
                    type="button"
                    className="grid size-8 place-items-center rounded-full text-[var(--muted)] hover:bg-[var(--inset)] hover:text-[var(--ink)] disabled:opacity-30"
                    disabled={selectedIndex >= findings.length - 1}
                    onClick={() => go(selectedIndex + 1)}
                    aria-label="다음 표현"
                  ><ChevronRight size={17} /></button>
                </>}
                {sheetOpen && (
                  <button
                    type="button"
                    className="grid size-8 place-items-center rounded-full text-[var(--muted)] hover:bg-[var(--inset)] hover:text-[var(--ink)] lg:hidden"
                    onClick={() => setSheetOpen(false)}
                    aria-label="비교 닫기"
                  ><X size={17} /></button>
                )}
              </div>
              {notice && (
                <p className="mb-4 flex items-start gap-2 rounded-lg bg-[var(--inset)] px-3 py-[9px] text-xs leading-[18px] text-[var(--muted)] lg:rounded-xl lg:px-4 lg:py-3 lg:leading-5" data-testid="analysis-notice">
                  {analysisQuery.isLoading && <LoaderCircle className="mt-0.5 shrink-0 animate-spin" size={13} />}
                  {notice}
                </p>
              )}
              {selectedFinding && (
                <>
                  <p data-coach="finding-label" className="mb-3 text-[11px] font-semibold text-[var(--ink-diff)]">
                    {selectedFinding.categories.map(findingCategoryLabel).join(' · ')}
                  </p>
                  <ComparisonPanel key={selectedFinding.id} finding={selectedFinding} article={article} />
                </>
              )}
            </div>
          </aside>
        </div>
      </main>
      {coachStep === 'TAP_FINDING' && coachFinding && (
        <CoachMark
          targets={[findingSelector(coachFinding.id)]}
          stepLabel="1 / 3"
          title="보라색 표현을 눌러 보세요"
          body="보라색 표현은 다른 보도와 다르게 쓴 표현이에요. 누르면 그 표현의 설명과 다른 보도의 표현을 함께 볼 수 있어요."
          primaryLabel="설명 보기"
          onPrimary={openCoachFinding}
          onSpotlight={openCoachFinding}
          secondaryLabel="건너뛰기"
          onSecondary={finishCoach}
          onDismiss={finishCoach}
        />
      )}
      {coachStep === 'ANNOTATION_DOCK' && selectedFinding && (() => {
        const hasComparisons = selectedFinding.comparison_articles.length > 0
        return (
          <CoachMark
            targets={['[data-coach="finding-label"]', '[data-testid="comparison-current-reference"]']}
            stepLabel={hasComparisons ? '2 / 3' : '2 / 2'}
            title="설명을 보고 비교해요"
            body={hasComparisons
              ? '라벨은 표현 차이의 종류예요. 아래에서 다른 보도의 표현을 함께 볼 수 있어요.'
              : '라벨은 표현 차이의 종류예요. 선택된 표현에 대한 설명을 이곳에서 확인해요.'}
            primaryLabel={hasComparisons ? '다음' : '완료'}
            onPrimary={() => (hasComparisons ? setCoach({ articleId: id, step: 'COMPARISON' }) : finishCoach())}
            secondaryLabel="건너뛰기"
            onSecondary={finishCoach}
            onDismiss={finishCoach}
          />
        )
      })()}
      {coachStep === 'COMPARISON' && (
        <CoachMark
          targets={['[data-coach="comparison"]']}
          stepLabel="3 / 3"
          title="다른 언론사는 이렇게 썼어요"
          body="표현을 누르면 문맥과 설명을 함께 볼 수 있어요."
          primaryLabel="완료"
          onPrimary={finishCoach}
          onDismiss={finishCoach}
        />
      )}
    </AppShell>
  )
}
