import type { Publisher } from './types'

export type PublisherListFilter = 'ALL' | 'SUBSCRIBED'

function normalizedName(publisher: Publisher) {
  return publisher.name.normalize('NFKC').trim().toLowerCase()
}

function nameOrder(a: Publisher, b: Publisher) {
  const latin = (p: Publisher) => {
    const first = normalizedName(p).charAt(0)
    return !((first >= '가' && first <= '힣') || (first >= 'ㄱ' && first <= 'ㅣ'))
  }
  return Number(latin(a)) - Number(latin(b))
    || (normalizedName(a) < normalizedName(b) ? -1 : normalizedName(a) > normalizedName(b) ? 1 : 0)
    || (a.code < b.code ? -1 : a.code > b.code ? 1 : 0)
}

/** 가나다순 for every publisher, or the subscribed ones in the order they were subscribed (android orderedPublishers). */
export function orderedPublishers(publishers: Publisher[], filter: PublisherListFilter = 'ALL'): Publisher[] {
  if (filter === 'ALL') return [...publishers].sort(nameOrder)
  return publishers.filter((p) => p.is_followed).sort((a, b) =>
    (a.follow_order ?? Number.MAX_SAFE_INTEGER) - (b.follow_order ?? Number.MAX_SAFE_INTEGER) || nameOrder(a, b))
}

export interface ArticleTeaser { id: string; title: string; thumbnail_url?: string | null }

export function hasImage(url: string | null | undefined) {
  return Boolean(url && /^https?:\/\//i.test(url))
}

/** Up to three headlines, plus two photo cards when two of the five newest have pictures (android
 * publisherPreviewLayout). */
export function publisherPreviewLayout(articles: ArticleTeaser[]) {
  const seen = new Set<string>()
  const recent = articles.filter((a) => !seen.has(a.id) && seen.add(a.id)).slice(0, 5)
  const candidates = recent.filter((a) => hasImage(a.thumbnail_url)).slice(0, 2)
  const candidateIds = new Set(candidates.map((a) => a.id))
  const headlineIds = new Set(recent.filter((a) => !candidateIds.has(a.id)).slice(0, 3).map((a) => a.id))
  if (candidates.length === 1) headlineIds.add(candidates[0].id)
  return {
    headlines: recent.filter((a) => headlineIds.has(a.id)),
    photos: candidates.length === 2 ? candidates : [],
  }
}
