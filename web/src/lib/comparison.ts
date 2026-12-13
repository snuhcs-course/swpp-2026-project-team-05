/**
 * The comparison panel's data, as the Android reader builds it (android/.../ui/screens/ExpressionPair.kt and
 * EditorialReaderPanels.kt): the outlets of a highlight sorted into 기준 / 비판·우려 / 옹호·기대 / 중립 / 그 밖의 표현,
 * and each outlet's passage with the sentences around it. Text is never generated or reworded here.
 */
import type { ComparisonArticle, Evidence, Finding } from './types'

/** The rubric labels a stored comparison summary may start with ("<label>: <reason>"), as the app names them. */
export const PAIR_CATEGORY_LABELS = [
  '보도 태도가 드러나는 표현', '발언을 규정하는 표현', '행위를 규정하는 표현', '정도를 강조하는 표현',
  '평가·감정이 담긴 표현', '한쪽의 명명이 반영된 표현', '확신·범주화가 드러나는 표현',
]

export const BASE_TITLE = '가장 담담하게 쓴 표현'

/** Splits a summary written as "<category label>: <reason>"; null for any other summary. */
export function pairRationale(summary: string): { label: string; reason: string } | null {
  const label = PAIR_CATEGORY_LABELS.find((name) => summary.startsWith(`${name}:`))
  if (!label) return null
  const reason = summary.slice(label.length + 1).trim()
  return reason ? { label, reason } : null
}

/** The one line shown under a page's passage: the reason of its own pair, never another page's. */
export function pairDescription(page: ComparisonArticle): string {
  const summary = pairEvidence(page)?.comparison_summary.trim() ?? ''
  return pairRationale(summary)?.reason ?? summary
}

/** The compared side of a page: its first BODY evidence with words, else its first evidence with words. */
export function pairEvidence(page: ComparisonArticle): Evidence | undefined {
  return page.evidence.find((e) => e.scope === 'BODY' && e.marker.text.trim())
    ?? page.evidence.find((e) => e.marker.text.trim())
}

/** The label of a message group's stance toward the highlight's target (SemEval-2016 favor / against / none). */
export function stanceLabel(stance: string): string {
  if (stance === 'AGAINST') return '비판·우려'
  if (stance === 'FAVOR') return '옹호·기대'
  return '중립'
}

const TONE_TITLES: Record<string, string> = {
  POS: '기대·긍정으로 전한 곳',
  FACT: '사실만 전한 곳',
  NEG: '우려·비판으로 전한 곳',
}

export type GlanceKind = 'BASE' | 'GROUP' | 'OTHER'

/** Outlets that share one wording: their page indices and the shared phrase. */
export interface GlanceVersion {
  pages: number[]
  includesCurrent: boolean
  phrase: string
}

export interface GlanceSection {
  kind: GlanceKind
  versions: GlanceVersion[]
  stance: string
  headline: string
}

/** The comparison pages in the order the panel lists them: the stored groups' order (기준 first, then each stance's
 * groups together), else the current article's tone first, else by category. Pages are only reordered. */
export function pagesInOrder(finding: Finding): ComparisonArticle[] {
  const pages = finding.comparison_articles
  const groups = finding.wording_groups
  if (groups) {
    const byStance = new Map<string, string[]>()
    for (const group of groups.groups) {
      byStance.set(group.stance, [...(byStance.get(group.stance) ?? []), ...group.versions.flat()])
    }
    const ids = [...new Set([...groups.base, ...[...byStance.values()].flat()])]
    const rank = (id: string) => { const i = ids.indexOf(id); return i < 0 ? ids.length : i }
    return [...pages].sort((a, b) => rank(a.article_id) - rank(b.article_id))
  }
  if (pages.some((page) => page.tone && TONE_TITLES[page.tone])) {
    const order = finding.tone === 'POS' ? ['POS', 'FACT', 'NEG'] : finding.tone === 'NEG' ? ['NEG', 'FACT', 'POS'] : ['FACT', 'NEG', 'POS']
    const rank = (tone = '') => { const i = order.indexOf(tone); return i < 0 ? order.length : i }
    return [...pages].sort((a, b) => rank(a.tone) - rank(b.tone))
  }
  const categoryOf = (page: ComparisonArticle) => pairRationale(pairEvidence(page)?.comparison_summary ?? '')?.label
  const order = [...new Set(pages.map(categoryOf).filter(Boolean))]
  const rank = (page: ComparisonArticle) => { const c = categoryOf(page); return c ? order.indexOf(c) : order.length }
  return [...pages].sort((a, b) => rank(a) - rank(b))
}

/** The sections of a finding whose pages are already in [pagesInOrder]: the 기준 version, each message group, then
 * the pages no group covers. Without stored groups, one section per tone (or category). The current article's own
 * version is marked but gets no row; sections left without another outlet are dropped. */
export function glanceSections(finding: Finding, currentArticleId: string): GlanceSection[] {
  const pages = finding.comparison_articles
  const index = new Map(pages.map((page, i) => [page.article_id, i]))
  const phraseOf = (i: number) => pairEvidence(pages[i])?.marker.text ?? ''
  const groups = finding.wording_groups
  if (!groups) {
    const byTone = pages.some((page) => page.tone && TONE_TITLES[page.tone])
    const headingOf = (page: ComparisonArticle) => byTone
      ? TONE_TITLES[page.tone ?? ''] ?? ''
      : pairRationale(pairEvidence(page)?.comparison_summary ?? '')?.label ?? ''
    const sections = new Map<string, number[]>()
    pages.forEach((page, i) => sections.set(headingOf(page), [...(sections.get(headingOf(page)) ?? []), i]))
    return [...sections].map(([headline, members]) => {
      const versions = new Map<string, number[]>()
      members.forEach((i) => { const key = phraseOf(i).trim() || `#${i}`; versions.set(key, [...(versions.get(key) ?? []), i]) })
      return {
        kind: 'OTHER' as const, stance: '', headline,
        versions: [...versions.values()].map((same) => ({ pages: same, includesCurrent: false, phrase: phraseOf(same[0]) })),
      }
    })
  }
  const covered = new Set<string>()
  const version = (ids: string[]): GlanceVersion | null => {
    const found = ids.flatMap((id) => (index.has(id) ? [index.get(id)!] : []))
    const current = Boolean(currentArticleId) && ids.includes(currentArticleId)
    if (!found.length && !current) return null
    ids.forEach((id) => covered.add(id))
    const phrase = current ? finding.source.marker.text : found.map(phraseOf).find(Boolean) ?? ''
    return { pages: found, includesCurrent: current, phrase }
  }
  const sections: GlanceSection[] = []
  const base = version(groups.base)
  if (base) sections.push({ kind: 'BASE', versions: [base], stance: '', headline: '' })
  for (const group of groups.groups) {
    const versions = group.versions.map(version).filter((v): v is GlanceVersion => v !== null)
    if (versions.length) sections.push({ kind: 'GROUP', versions, stance: group.stance, headline: group.headline })
  }
  const rest = pages.flatMap((page, i) => (covered.has(page.article_id) ? [] : [i]))
  if (rest.length) {
    sections.push({
      kind: 'OTHER', stance: '', headline: '그 밖의 표현',
      versions: rest.map((i) => ({ pages: [i], includesCurrent: false, phrase: phraseOf(i) })),
    })
  }
  return sections
}

/** The section holding the current article's own wording, if any. */
export function currentSection(sections: GlanceSection[]): GlanceSection | undefined {
  return sections.find((section) => section.versions.some((v) => v.includesCurrent))
}

/** The sections the list shows: only versions with another outlet, and sections with the same stance (or heading)
 * shown under one heading. */
export function listedBuckets(sections: GlanceSection[]): GlanceSection[][] {
  const kept = sections.flatMap((section) => {
    const versions = section.versions.filter((v) => v.pages.length > 0).map((v) => ({ ...v, includesCurrent: false }))
    return versions.length ? [{ ...section, versions }] : []
  })
  const buckets = new Map<string, GlanceSection[]>()
  for (const section of kept) {
    const key = `${section.kind}:${section.kind === 'GROUP' ? section.stance : section.headline}`
    buckets.set(key, [...(buckets.get(key) ?? []), section])
  }
  return [...buckets.values()]
}

/** The heading of a bucket of sections. */
export function bucketTitle(section: GlanceSection): string {
  if (section.kind === 'BASE') return `기준 · ${BASE_TITLE}`
  if (section.kind === 'GROUP') return stanceLabel(section.stance)
  return section.headline || '다른 표현'
}

const BLANK_LINES = /[ \t]*\n\s*/g

function endsSentence(body: string[], i: number) {
  return body[i] === '\n' || ('.?!'.includes(body[i]) && (i + 1 === body.length || /\s/.test(body[i + 1])))
}

/** A stretch of an article around one passage: its text, and where the passage's marker lies in it. */
export interface PassageExcerpt {
  text: string
  marker: { start: number; end: number }
}

/**
 * The evidence sentence of [body] with up to [around] sentences before and after it, each side capped at [maxSide]
 * characters (cut with "…"). Null when the ranges do not fit the body. Offsets are code points, as the API sends.
 */
export function passageExcerpt(body: string, evidence: Evidence, around = 1, maxSide = 220): PassageExcerpt | null {
  const chars = Array.from(body)
  const sentence = { start: evidence.sentence.start, end: evidence.sentence.end }
  const marker = { start: sentence.start + evidence.marker.start_in_sentence, end: sentence.start + evidence.marker.end_in_sentence }
  if (sentence.start < 0 || sentence.end > chars.length || sentence.start >= sentence.end ||
      marker.start < sentence.start || marker.end > sentence.end || marker.start >= marker.end) return null
  let start = sentence.start
  for (let n = 0; n < around; n++) {
    let j = start - 1
    while (j >= 0 && /\s/.test(chars[j])) j--
    if (j < 0) break
    j--
    while (j >= 0 && !endsSentence(chars, j)) j--
    start = j + 1
  }
  while (start < sentence.start && /\s/.test(chars[start])) start++
  let end = sentence.end
  for (let n = 0; n < around; n++) {
    let j = end
    while (j < chars.length && /\s/.test(chars[j])) j++
    if (j >= chars.length) break
    while (j < chars.length && !endsSentence(chars, j)) j++
    end = j < chars.length && chars[j] !== '\n' ? j + 1 : j
  }
  while (end > sentence.end && /\s/.test(chars[end - 1])) end--
  const cutStart = start < sentence.start - maxSide
  const cutEnd = end > sentence.end + maxSide
  if (cutStart) start = sentence.start - maxSide
  if (cutEnd) end = sentence.end + maxSide
  const tidy = (part: string) => part.replace(BLANK_LINES, '\n')
  const before = (cutStart ? '…' : '') + tidy(chars.slice(start, sentence.start).join(''))
  const text = before + chars.slice(sentence.start, sentence.end).join('') +
    tidy(chars.slice(sentence.end, end).join('')) + (cutEnd ? '…' : '')
  const shift = Array.from(before).length - sentence.start
  return { text, marker: { start: marker.start + shift, end: marker.end + shift } }
}
