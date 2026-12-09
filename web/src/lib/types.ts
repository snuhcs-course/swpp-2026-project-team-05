export type NewsCategory = 'POLITICS' | 'SOCIETY' | 'ECONOMY'
export const NEWS_CATEGORIES: readonly NewsCategory[] = ['POLITICS', 'SOCIETY', 'ECONOMY']
export type AnalysisState = 'NOT_STARTED' | 'PROCESSING' | 'READY' | 'PARTIAL' | 'FAILED'
export type FeedScope = 'ALL' | 'FOLLOWING'

export interface User {
  id: string
  email: string
  username: string
  is_developer: boolean
}

export interface Session {
  token: string
  expires_at: string
  user: User
}

export interface Publisher {
  code: string
  name: string
  logo_url: string
  is_followed?: boolean
  /** The viewer's subscription order (GET /publishers); null when not followed. */
  follow_order?: number | null
  /** Up to five of the publisher's newest feed articles (GET /publishers). */
  recent_articles?: PublisherArticlePreview[]
}

export interface PublisherArticlePreview {
  id: string
  title: string
  published_at: string
  thumbnail_url?: string | null
}

export interface ArticleSummary {
  id: string
  publisher: Publisher
  title: string
  category: NewsCategory
  published_at: string
  analysis_state: AnalysisState
  is_saved: boolean
  saved_at?: string
  search_excerpt?: string | null
  thumbnail_url?: string | null
}

/** One event in the news feed: the article shown for it and how many outlets cover it (server list_stories). */
export interface StorySummary {
  story_key: string
  representative_article: ArticleSummary
  publisher_count: number
  publishers: Publisher[]
  latest_published_at: string
}

export interface StoryPage {
  items: StorySummary[]
  next_cursor: string | null
}

export interface TrendItem {
  kind: 'POPULAR' | 'LATEST'
  rank: number | null
  previous_rank: number | null
  movement: 'UP' | 'DOWN' | 'NEW' | null
  story: StorySummary
}

export interface TrendPage { items: TrendItem[] }

/** The article reactions, in the app's order (server ReactionKind). */
export type ReactionKind = 'RECOMMEND' | 'LIKE' | 'MOVED' | 'ANGRY' | 'SAD'
export const REACTION_KINDS: readonly ReactionKind[] = ['RECOMMEND', 'LIKE', 'MOVED', 'ANGRY', 'SAD']

export interface ArticleReactions {
  article_id: string
  counts: Record<ReactionKind, number>
  my_reaction: ReactionKind | null
}

/** 속보 (a breaking headline for two hours) and 이슈 (the stories most reacted to in a day) on Home. */
export interface HomeHighlights {
  generated_at: string
  breaking: { article: ArticleSummary; expires_at: string } | null
  issue: { story: StorySummary; reaction_user_count: number } | null
  issues?: { story: StorySummary; reaction_user_count: number }[]
}

export interface WeatherSnapshot {
  city: string
  temperature: number
  minimum: number
  maximum: number
  condition: 'CLEAR' | 'CLOUDY' | 'RAIN' | 'SNOW'
  observed_at: string
}

export interface MarketQuote {
  id: 'KOSPI' | 'USD_KRW' | 'NASDAQ' | 'SP500'
  value: number
  change: number
  change_percent: number
  observed_at: string
  is_closed: boolean
}

export interface BodyFormattingRange {
  kind: 'SUMMARY' | 'CAPTION'
  start: number
  end: number
}

export interface ArticleDetail extends ArticleSummary {
  body: string
  original_url: string
  content_hash: string
  body_formatting?: BodyFormattingRange[]
}

export interface TextRange {
  start: number
  end: number
  text: string
}

export interface MarkerRange {
  start_in_sentence: number
  end_in_sentence: number
  text: string
}

export interface Evidence {
  scope: 'TITLE' | 'BODY'
  sentence: TextRange
  marker: MarkerRange
  target_owner: string
  target_speaker_label: string
  comparison_summary: string
}

export interface ComparisonArticle {
  article_id: string
  publisher: Publisher
  title: string
  published_at: string
  original_url: string
  body: string
  evidence: Evidence[]
  /** The wording's tone (server/wording_tone.py): POS, FACT, NEG, or empty. */
  tone?: string
}

/** One message group of a highlight's outlets: its stance toward the target, a one-line headline, and the versions
 * (article ids that share one wording) in it (server/wording_groups.py). */
export interface WordingGroup {
  headline: string
  stance: 'AGAINST' | 'FAVOR' | 'NONE' | string
  versions: string[][]
}

export interface WordingGroups {
  target: string
  /** The plainest version: the reference the other wordings are read against. */
  base: string[]
  groups: WordingGroup[]
}

export interface Finding {
  id: string
  categories: string[]
  source: {
    scope: 'TITLE' | 'BODY'
    sentence: TextRange
    marker: MarkerRange
  }
  explanation: string
  comparison_overview: string
  comparison_articles: ComparisonArticle[]
  tone?: string
  wording_groups?: WordingGroups | null
}

export type EconomicStance = 'CONCERN' | 'OPTIMISM' | 'LIMITED' | 'OBSERVED'

export interface EconomicView {
  channels: string[]
  stance: EconomicStance
  direction: 'UP' | 'DOWN' | 'SWING' | null
  phrase: string
  sentence: TextRange & { scope: 'TITLE' | 'BODY' }
}

export interface EconomicOutlet {
  article_id: string
  publisher: Publisher
  title: string
  views: EconomicView[]
}

export interface EconomicLens {
  event: string
  /** This article's stance on the event and a one-line summary, when the analysis has one. */
  position?: { stance: string; summary: string } | null
  views: EconomicView[]
  others: EconomicOutlet[]
}

/** A Media Frames Corpus frame (Card et al., 2015) and one sentence of the article's own text that shows it. */
export interface FrameOutlet {
  article_id: string
  publisher: Publisher
  title: string
  frame: string
  sentence: string
  /** The outlet's positions on the event's issues (from the issue table); empty when it only reports facts. */
  positions: { issue: string; position: string }[]
}

export interface OutletRef {
  article_id: string
  publisher: Publisher
}

/** One pairwise A-G item inside an issue or fact group: both outlets' phrases, stored once for both articles. */
export interface IssueWording {
  left: OutletRef & { phrase: string }
  right: OutletRef & { phrase: string }
  code: string
  explanation: string
}

/** One issue of the event, seen from the article being read. */
export interface IssueView {
  question: string
  kind: 'contested' | 'one_side' | 'common_fact'
  own: { covered: boolean; fact_only: boolean; position: string | null }
  /** Positions taken, each with the other outlets taking it (`voice`: the speaker when the outlet's position comes
   * from words it quotes); `is_own` marks this article's position. */
  positions: { label: string; is_own: boolean; outlets: (OutletRef & { voice?: string | null })[] }[]
  fact_only_outlets: OutletRef[]
  wordings: IssueWording[]
}

/** What the article puts in front in its headline and lead: its own position, the voices it quotes, or the fact its
 * headline adds (its own words). */
export interface FrameFront {
  kind: 'position' | 'voices' | 'fact'
  label?: string
  phrase?: string
  voices?: { speaker: string; quote: string }[]
}

export interface FrameLens {
  event: string
  frame: string
  sentence: (TextRange & { scope: 'TITLE' | 'BODY' }) | null
  front?: FrameFront | null
  others: FrameOutlet[]
  issues: IssueView[]
  /** What the outlets report alike (the event's facts), with the wording differences found inside them. */
  facts: { label: string; outlets: number; wordings: IssueWording[] }[]
}

/** What a politics or society article focuses on, and how the other outlets lean (server/view_card.py). */
export interface ViewCard {
  sentence: string
  others: { label: string; count: number }[]
  /** This article's side, neutral or fact, the other side (or favor / neutral / against), each label with its outlets. */
  groups?: { side: string; title: string; items: { label: string; articles: OutletRef[] }[] }[]
}

export interface Analysis {
  state: AnalysisState
  version: string
  source_content_hash: string
  findings: Finding[]
  economic?: EconomicLens | null
  frame?: FrameLens | null
  view_card?: ViewCard | null
}

export interface ArticlePage {
  items: ArticleSummary[]
  next_cursor: string | null
  total_count?: number
}

export interface SavedArticleMutation {
  article_id: string
  is_saved: true
  saved_at: string
}

export interface ApiErrorBody {
  error?: {
    code?: string
    message?: string
    fields?: Record<string, string>
  }
}
