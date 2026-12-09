import type {
  Analysis,
  ApiErrorBody,
  ArticleDetail,
  ArticlePage,
  ArticleReactions,
  FeedScope,
  HomeHighlights,
  MarketQuote,
  NewsCategory,
  Publisher,
  ReactionKind,
  SavedArticleMutation,
  Session,
  StoryPage,
  TrendPage,
  User,
  WeatherSnapshot,
} from './types'
import { guestViewerId } from './guestViewer'

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL ?? '').replace(/\/$/, '')

export class ApiError extends Error {
  status: number
  code?: string
  fields: Record<string, string>
  retryAfterSeconds?: number

  constructor(
    message: string,
    status: number,
    code?: string,
    fields: Record<string, string> = {},
    retryAfterSeconds?: number,
  ) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
    this.fields = fields
    this.retryAfterSeconds = retryAfterSeconds
  }
}

export function boundedRetryAfter(value: string | null): number {
  const raw = value?.trim() ?? ''
  const seconds = /^[+-]?\d+$/.test(raw) ? Number(raw) : NaN
  return Math.min(3600, Math.max(1, Number.isSafeInteger(seconds) ? seconds : 60))
}

export interface ArticleQuery {
  category?: NewsCategory
  scope?: FeedScope
  publishers?: string[]
  query?: string
  cursor?: string
}

export interface EmailProof { challenge_id: string; verification_code: string }
export interface EmailChallenge { challenge_id: string; expires_at: string; retry_after: number }

export function articleQueryString({ category, scope = 'ALL', publishers = [], query, cursor }: ArticleQuery) {
  const params = new URLSearchParams({ limit: '20' })
  if (category) params.set('category', category)
  params.set('scope', scope)
  publishers.forEach((publisher) => params.append('publisher', publisher))
  if (query) {
    params.set('q', query)
    params.set('include_total', '0')
  }
  if (cursor) params.set('cursor', cursor)
  return params.toString()
}

async function request<T>(
  path: string,
  options: RequestInit = {},
  token?: string,
): Promise<T> {
  const response = await fetch(`${API_BASE_URL}${path}`, {
    ...options,
    headers: {
      Accept: 'application/json',
      ...(options.body ? { 'Content-Type': 'application/json' } : {}),
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
      ...options.headers,
    },
  })

  if (!response.ok) {
    const body = (await response.json().catch(() => ({}))) as ApiErrorBody
    const errorCode = body.error?.code
    const englishMessage: Record<string, string> = {
      AUTH_REQUIRED: 'Your session has expired. Please sign in again.',
      INVALID_CREDENTIALS: 'We could not verify those credentials.',
      VALIDATION_ERROR: 'Please review the details and try again.',
      NOT_FOUND: 'The requested item could not be found.',
      INVALID_CURSOR: 'The feed has changed. Please refresh and try again.',
      RATE_LIMITED: 'Too many attempts. Please try again shortly.',
      AUTH_UNAVAILABLE: 'Account services are temporarily unavailable. Please try again.',
      MAIL_UNAVAILABLE: 'Email verification is temporarily unavailable. Please try again later.',
      EMAIL_VERIFICATION_REQUIRED: 'Please check the verification code sent to your email.',
      INVALID_PROOF: 'The code is incorrect or has expired. Please check it or request a new one.',
    }
    throw new ApiError(
      (response.status === 429 ? englishMessage.RATE_LIMITED : errorCode && englishMessage[errorCode]) ?? 'We could not complete the request.',
      response.status,
      response.status === 429 ? 'RATE_LIMITED' : errorCode,
      body.error?.fields,
      response.status === 429 ? boundedRetryAfter(response.headers.get('Retry-After')) : undefined,
    )
  }
  if (response.status === 204) return undefined as T
  return response.json() as Promise<T>
}

export const api = {
  login(identifier: string, password: string) {
    return request<Session>('/api/v1/auth/login', {
      method: 'POST',
      body: JSON.stringify({ identifier, password }),
    })
  },

  register(email: string, username: string, password: string, proof: EmailProof) {
    return request<Session>('/api/v1/auth/register', {
      method: 'POST',
      body: JSON.stringify({ email, username, password, password_confirmation: password, ...proof }),
    })
  },

  startEmail(email: string, purpose: 'SIGNUP' | 'RESET') {
    return request<EmailChallenge>('/api/v1/auth/email/start', {
      method: 'POST', body: JSON.stringify({ email, purpose }),
    })
  },

  resetPassword(proof: EmailProof, password: string, confirmation: string) {
    return request<void>('/api/v1/auth/password/reset', { method: 'POST',
      body: JSON.stringify({ ...proof, password, password_confirmation: confirmation }) })
  },

  logout(token: string) {
    return request<void>('/api/v1/auth/logout', { method: 'POST' }, token)
  },

  async me(token: string) {
    const body = await request<{ user: User }>('/api/v1/auth/me', {}, token)
    return body.user
  },

  async publishers(token?: string) {
    const body = await request<{ items: Publisher[] }>('/api/v1/publishers', {}, token)
    return body.items
  },

  async replaceFollowedPublishers(token: string, publisherCodes: string[]) {
    const body = await request<{ publisher_codes: string[] }>(
      '/api/v1/me/followed-publishers',
      {
        method: 'PUT',
        body: JSON.stringify({ publisher_codes: publisherCodes }),
      },
      token,
    )
    return body.publisher_codes
  },

  articles(token: string | undefined, options: ArticleQuery) {
    return request<ArticlePage>(
      `/api/v1/articles?${articleQueryString(options)}`,
      {},
      token,
    )
  },

  stories(token: string | undefined, { category, scope = 'ALL', cursor }: Pick<ArticleQuery, 'category' | 'scope' | 'cursor'>) {
    const params = new URLSearchParams({ limit: '20', scope })
    if (category) params.set('category', category)
    if (cursor) params.set('cursor', cursor)
    return request<StoryPage>(`/api/v1/stories?${params}`, {}, token)
  },

  trends(token?: string) {
    return request<TrendPage>('/api/v1/trends', {}, token)
  },

  weather() {
    return request<WeatherSnapshot>('/api/v1/weather')
  },

  markets() {
    return request<{ items: MarketQuote[] }>('/api/v1/markets')
  },

  article(token: string | undefined, id: string) {
    return request<ArticleDetail>(`/api/v1/articles/${id}`, {}, token)
  },

  analysis(token: string | undefined, id: string) {
    return request<Analysis>(`/api/v1/articles/${id}/analysis`, {}, token)
  },

  savedArticles(token: string, cursor?: string) {
    const params = new URLSearchParams({ limit: '20' })
    if (cursor) params.set('cursor', cursor)
    return request<ArticlePage>(`/api/v1/saved-articles?${params}`, {}, token)
  },

  saveArticle(token: string, id: string) {
    return request<SavedArticleMutation>(
      `/api/v1/saved-articles/${id}`,
      { method: 'PUT' },
      token,
    )
  },

  removeSavedArticle(token: string, id: string) {
    return request<void>(
      `/api/v1/saved-articles/${id}`,
      { method: 'DELETE' },
      token,
    )
  },

  reactions(token: string | undefined, id: string) {
    return request<ArticleReactions>(`/api/v1/articles/${encodeURIComponent(id)}/reactions`, {}, token)
  },

  /** Sets the viewer's reaction, or clears it with null. */
  setReaction(token: string, id: string, kind: ReactionKind | null) {
    return request<ArticleReactions>(
      `/api/v1/articles/${encodeURIComponent(id)}/reactions`,
      kind ? { method: 'PUT', body: JSON.stringify({ reaction: kind }) } : { method: 'DELETE' },
      token,
    )
  },

  /** One qualified read for 실시간 트렌드; a guest is counted by its browser's random id. */
  recordView(token: string | undefined, id: string) {
    return request<void>(
      `/api/v1/articles/${encodeURIComponent(id)}/view`,
      { method: 'POST', body: '{}', headers: token ? {} : { 'X-Guest-Viewer': guestViewerId() } },
      token,
    )
  },

  homeHighlights(token?: string) {
    return request<HomeHighlights>('/api/v1/home-highlights', {}, token)
  },
}
