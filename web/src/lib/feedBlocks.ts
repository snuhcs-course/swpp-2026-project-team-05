import type { StorySummary } from './types'

export type FeedBlock =
  | { kind: 'headline'; key: string; story: StorySummary }
  | { kind: 'photos'; key: string; stories: StorySummary[] }

export function hasThumbnail(story: StorySummary) {
  return /^https?:\/\//.test(story.representative_article.thumbnail_url ?? '')
}

/**
 * The news feed's rows, as the Android DiscoveryFeed lays them out: within every 8 stories, the ones with a picture
 * go first in pairs of photo cards (an odd one out stays a headline), then the rest as headline rows. Each loaded page
 * is laid out on its own so an earlier page never moves when the next one arrives; a story seen before is skipped.
 */
export function feedBlocks(pages: StorySummary[][]): FeedBlock[] {
  const blocks: FeedBlock[] = []
  const seen = new Set<string>()
  for (const page of pages) {
    const fresh = page.filter((story) => !seen.has(story.story_key) && Boolean(seen.add(story.story_key)))
    for (let start = 0; start < fresh.length; start += 8) {
      const batch = fresh.slice(start, start + 8)
      const candidates = batch.filter(hasThumbnail)
      const photos = candidates.slice(0, candidates.length - (candidates.length % 2))
      const photoKeys = new Set(photos.map((story) => story.story_key))
      for (let i = 0; i < photos.length; i += 2) {
        blocks.push({ kind: 'photos', key: `photos:${photos[i].story_key}`, stories: photos.slice(i, i + 2) })
      }
      for (const story of batch) {
        if (!photoKeys.has(story.story_key)) blocks.push({ kind: 'headline', key: `headline:${story.story_key}`, story })
      }
    }
  }
  return blocks
}
