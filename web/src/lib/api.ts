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
/** GET /api/v1/auth/options: which sign-in methods the server has configured. */
export interface AuthOptions { email_enabled: boolean; google_client_id: string | null; kakao_native_key: string | null }
/** A single-use, five-minute social sign-in challenge; the provider's ID token must carry `nonce`. */
export interface SocialChallenge { challenge_id: string; nonce: string; client_id: string }
/** GET /api/v1/auth/methods (server auth_ownership.methods_payload). */
export interface AuthMethods { email: string | null; email_verified: boolean; has_password: boolean; providers: string[] }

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
    const body = ((await response.json().catch(() => null)) ?? {}) as ApiErrorBody
    const errorCode = body.error?.code
    // Like the app (NewsApi.kt), show the server's own Korean message; these cover responses without one
    // (a gateway's HTML error page, a non-JSON 429), worded as the app and server word them.
    const koreanMessage: Record<string, string> = {
      AUTH_REQUIRED: '로그인이 만료됐어요. 다시 로그인해 주세요.',
      INVALID_CREDENTIALS: '로그인 정보를 확인해 주세요.',
      VALIDATION_ERROR: '입력 내용을 확인해 주세요.',
      NOT_FOUND: '요청한 내용을 찾을 수 없어요.',
      INVALID_CURSOR: '목록을 처음부터 다시 불러와 주세요.',
      RATE_LIMITED: '요청이 많아요. 잠시 후 다시 시도해 주세요.',
      AUTH_UNAVAILABLE: '지금은 로그인 요청을 처리할 수 없어요. 잠시 후 다시 시도해 주세요.',
      MAIL_UNAVAILABLE: '인증메일을 보내지 못했어요. 잠시 후 다시 시도해 주세요.',
      EMAIL_VERIFICATION_REQUIRED: '이메일 인증번호를 확인해 주세요.',
      INVALID_PROOF: '인증번호가 올바르지 않거나 만료됐어요. 다시 확인해 주세요.',
      PROVIDER_UNAVAILABLE: '로그인 서비스에 연결하지 못했어요. 다시 시도해 주세요.',
      INVALID_PROVIDER_TOKEN: '소셜 로그인 정보를 확인하지 못했어요.',
      ACCOUNT_LINK_REQUIRED: '이미 가입된 이메일이에요. 기존 방법으로 로그인한 뒤 MY에서 연결해 주세요.',
      IDENTITY_CONFLICT: '다른 로그인 요청이 먼저 완료됐어요. 다시 시도해 주세요.',
    }
    const code = response.status === 429 ? 'RATE_LIMITED' : errorCode
    const serverMessage = typeof body.error?.message === 'string' ? body.error.message.trim() : ''
    throw new ApiError(
      serverMessage || (code && koreanMessage[code]) || '요청을 처리하지 못했어요. 다시 시도해 주세요.',
      response.status,
      code,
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

  authOptions() {
    return request<AuthOptions>('/api/v1/auth/options')
  },

  socialChallenge(provider: 'GOOGLE') {
    return request<SocialChallenge>('/api/v1/auth/social/challenge', {
      method: 'POST', body: JSON.stringify({ provider, action: 'LOGIN' }),
    })
  },

  socialLogin(challengeId: string, idToken: string) {
    return request<Session>('/api/v1/auth/social', {
      method: 'POST', body: JSON.stringify({ challenge_id: challengeId, id_token: idToken }),
    })
  },

  authMethods(token: string) {
    return request<AuthMethods>('/api/v1/auth/methods', {}, token)
  },

  /** MY → 로그인 방법 → 인증하기: a code to the signed-in account's own email. */
  startEmailVerification(token: string) {
    return request<EmailChallenge>('/api/v1/auth/email/start', {
      method: 'POST', body: JSON.stringify({ purpose: 'VERIFY' }),
    }, token)
  },

  verifyEmail(token: string, proof: EmailProof) {
    return request<AuthMethods>('/api/v1/auth/email/verify', { method: 'POST', body: JSON.stringify(proof) }, token)
  },

  deleteAccount(token: string, password: string) {
    return request<void>('/api/v1/auth/account/delete', {
      method: 'POST', body: JSON.stringify({ confirm: true, password }),
    }, token)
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
