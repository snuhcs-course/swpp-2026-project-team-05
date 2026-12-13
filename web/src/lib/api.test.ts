import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, api, articleQueryString, boundedRetryAfter } from './api'

beforeEach(() => {
  vi.restoreAllMocks()
})

describe('authentication retry metadata', () => {
  it('sends verification proofs in JSON and never in the URL', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch')
      .mockResolvedValueOnce(new Response(JSON.stringify({ challenge_id: 'proof', expires_at: '2099-11-30T00:00:00Z', retry_after: 60 }), { status: 202 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({ token: 'new-session' }), { status: 201 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
    await api.startEmail('reader@example.com', 'SIGNUP')
    const proof = { challenge_id: 'proof', verification_code: '246801' }
    await api.register('reader@example.com', 'reader', 'private-password', proof)
    await api.resetPassword(proof, 'updated-password', 'updated-password')
    expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/auth/register')
    expect(JSON.parse(fetchMock.mock.calls[1][1]!.body as string)).toMatchObject(proof)
    expect(fetchMock.mock.calls[2][0]).toBe('/api/v1/auth/password/reset')
    expect(JSON.parse(fetchMock.mock.calls[2][1]!.body as string)).toMatchObject({ ...proof, password_confirmation: 'updated-password' })
  })
  it('bounds missing, malformed, negative and extreme delays', () => {
    for (const [value, expected] of [[null, 60], ['bad', 60], ['-1', 1], ['0', 1], ['3601', 3600], ['9999999999999999999999', 60]] as const) {
      expect(boundedRetryAfter(value)).toBe(expected)
    }
  })
  it('reads Retry-After even when a gateway sends a non-JSON 429', async () => {
    vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(new Response('<html>limited</html>', {
      status: 429, headers: { 'Retry-After': '12' },
    }))
    const failure = await api.login('reader', 'private-password').catch((error) => error)
    expect(failure).toBeInstanceOf(ApiError)
    expect(failure.code).toBe('RATE_LIMITED')
    expect(failure.retryAfterSeconds).toBe(12)
  })
})

describe('articleQueryString', () => {
  it('encodes search, filters, and cursor without losing repeated publishers', () => {
    const query = new URLSearchParams(articleQueryString({
      category: 'POLITICS',
      scope: 'FOLLOWING',
      publishers: ['yna', 'mbc'],
      query: '추미애 발언',
      cursor: 'opaque+cursor',
    }))

    expect(query.get('category')).toBe('POLITICS')
    expect(query.get('limit')).toBe('20')
    expect(query.get('scope')).toBe('FOLLOWING')
    expect(query.getAll('publisher')).toEqual(['yna', 'mbc'])
    expect(query.get('q')).toBe('추미애 발언')
    expect(query.get('include_total')).toBe('0')
    expect(query.get('cursor')).toBe('opaque+cursor')
  })

  it('keeps the ordinary feed request free of search-only parameters', () => {
    const query = new URLSearchParams(articleQueryString({
      category: 'SOCIETY',
      publishers: [],
    }))

    expect(query.has('q')).toBe(false)
    expect(query.has('include_total')).toBe(false)
    expect(query.has('cursor')).toBe(false)
    expect(query.get('scope')).toBe('ALL')
  })

  it('omits category for a corpus-wide search', () => {
    const query = new URLSearchParams(articleQueryString({
      query: '공통 검색어',
    }))

    expect(query.has('category')).toBe(false)
    expect(query.get('q')).toBe('공통 검색어')
    expect(query.get('scope')).toBe('ALL')
  })
})

describe('publisher follows API', () => {
  it('replaces the complete followed-publisher set', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch').mockResolvedValueOnce(
      new Response(JSON.stringify({ publisher_codes: ['yna', 'mbc'] }), { status: 200 }),
    )

    await expect(api.replaceFollowedPublishers('token', ['yna', 'mbc']))
      .resolves.toEqual(['yna', 'mbc'])
    expect(fetchMock).toHaveBeenCalledWith(
      '/api/v1/me/followed-publishers',
      expect.objectContaining({
        method: 'PUT',
        body: JSON.stringify({ publisher_codes: ['yna', 'mbc'] }),
        headers: expect.objectContaining({ Authorization: 'Bearer token' }),
      }),
    )
  })
})

describe('saved articles API', () => {
  it('lists, saves, and removes through the authenticated contract', async () => {
    const fetchMock = vi.spyOn(globalThis, 'fetch')
    fetchMock
      .mockResolvedValueOnce(new Response(JSON.stringify({ items: [], next_cursor: null }), { status: 200 }))
      .mockResolvedValueOnce(new Response(JSON.stringify({
        article_id: 'article-1',
        is_saved: true,
        saved_at: '2026-11-02T17:00:00+09:00',
      }), { status: 200 }))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    await api.savedArticles('token', 'saved cursor')
    await api.saveArticle('token', 'article-1')
    await api.removeSavedArticle('token', 'article-1')

    expect(fetchMock.mock.calls[0][0]).toBe('/api/v1/saved-articles?limit=20&cursor=saved+cursor')
    expect(fetchMock.mock.calls[0][1]).toMatchObject({
      headers: expect.objectContaining({ Authorization: 'Bearer token' }),
    })
    expect(fetchMock.mock.calls[1][0]).toBe('/api/v1/saved-articles/article-1')
    expect(fetchMock.mock.calls[1][1]).toMatchObject({ method: 'PUT' })
    expect(fetchMock.mock.calls[2][1]).toMatchObject({ method: 'DELETE' })
  })
})
