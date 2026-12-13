import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../lib/api'
import { feedBlocks } from '../lib/feedBlocks'
import type { ArticleSummary, StorySummary } from '../lib/types'
import { FeedPage } from './FeedPage'

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({
    session: {
      token: 'test-token',
      user: {
        id: 'user-1',
        username: 'admin',
        email: 'admin@example.com',
        is_developer: true,
      },
    },
    logout: vi.fn(),
  }),
}))

vi.mock('../lib/api', () => ({
  api: {
    publishers: vi.fn(),
    stories: vi.fn(),
    articles: vi.fn(),
    replaceFollowedPublishers: vi.fn(),
    trends: vi.fn(),
    weather: vi.fn(),
    markets: vi.fn(),
    homeHighlights: vi.fn(),
  },
}))

function LocationProbe() {
  return <output aria-label="location-search">{useLocation().search}</output>
}

function renderFeed(initialEntry = '/?category=POLITICS') {
  const client = new QueryClient({
    defaultOptions: { queries: { retry: false, gcTime: 0 } },
  })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={[initialEntry]}>
        <FeedPage />
        <LocationProbe />
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

function summary(id: string, title: string, extra: Partial<ArticleSummary> = {}): ArticleSummary {
  return {
    id,
    title,
    publisher: { code: 'yna', name: 'Yonhap News', logo_url: '' },
    category: 'POLITICS',
    published_at: '2026-11-05T12:00:00+09:00',
    analysis_state: 'READY',
    is_saved: false,
    ...extra,
  }
}

function story(id: string, title: string, { publishers = 1, photo = false } = {}): StorySummary {
  return {
    story_key: `cluster:${id}`,
    representative_article: summary(id, title, photo ? { thumbnail_url: `https://img.example.com/${id}.jpg` } : {}),
    publisher_count: publishers,
    publishers: [],
    latest_published_at: '2026-11-05T12:00:00+09:00',
  }
}

describe('feedBlocks', () => {
  it('pairs pictured stories into photo rows and keeps the rest (and an odd one out) as headlines', () => {
    const stories = [
      story('a', 'A', { photo: true }), story('b', 'B'), story('c', 'C', { photo: true }),
      story('d', 'D', { photo: true }), story('a', 'A again', { photo: true }),
    ]
    expect(feedBlocks([stories]).map((block) => block.kind === 'photos'
      ? block.stories.map((s) => s.representative_article.id).join('+')
      : block.story.representative_article.id))
      .toEqual(['a+c', 'b', 'd'])
  })
})

describe('FeedPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.publishers).mockResolvedValue([
      { code: 'yna', name: 'Yonhap News', logo_url: '', is_followed: false },
      { code: 'mbc', name: 'MBC', logo_url: '', is_followed: true },
    ])
    vi.mocked(api.stories).mockResolvedValue({ items: [], next_cursor: null })
    vi.mocked(api.articles).mockResolvedValue({ items: [], next_cursor: null })
    vi.mocked(api.replaceFollowedPublishers).mockResolvedValue(['yna', 'mbc'])
    vi.mocked(api.trends).mockResolvedValue({ items: [] })
    vi.mocked(api.weather).mockRejectedValue(new Error('offline'))
    vi.mocked(api.markets).mockRejectedValue(new Error('offline'))
    vi.mocked(api.homeHighlights).mockResolvedValue({ generated_at: '2026-12-09T12:00:00+09:00', breaking: null, issue: null, issues: [] })
  })

  it('lists the section\'s stories as photo cards and headlines with their outlet count', async () => {
    vi.mocked(api.stories).mockResolvedValueOnce({
      items: [
        story('p1', '사진 기사 하나', { photo: true, publishers: 3 }),
        story('p2', '사진 기사 둘', { photo: true }),
        story('h1', '헤드라인 기사', { publishers: 2 }),
      ],
      next_cursor: 'next',
    })
    renderFeed()

    const list = await screen.findByRole('region', { name: '뉴스 목록' })
    expect(api.stories).toHaveBeenCalledWith('test-token', expect.objectContaining({ category: 'POLITICS', scope: 'ALL' }))
    expect(list.querySelectorAll('img')).toHaveLength(2)
    expect(within(list).getByRole('link', { name: /사진 기사 하나/ })).toHaveAttribute('href', '/articles/p1')
    expect(within(list).getByText('· 3개 언론사')).toBeInTheDocument()
    expect(within(list).getByRole('link', { name: /헤드라인 기사/ })).toHaveTextContent('· 2개 언론사')
    expect(screen.getByRole('button', { name: '기사 더 보기' })).toBeInTheDocument()
  })

  it('shows the app briefing beside the feed: weather, KOSPI and the other quotes, and the top trends', async () => {
    vi.mocked(api.weather).mockResolvedValueOnce({ city: '서울', temperature: 4.9, minimum: 4.8, maximum: 6.8, condition: 'CLOUDY', observed_at: '2026-12-09T18:15:00+09:00' })
    vi.mocked(api.markets).mockResolvedValueOnce({ items: [
      { id: 'KOSPI', value: 5260.88, change: -67.53, change_percent: -1.27, observed_at: '2026-12-09T16:15:00+09:00', is_closed: true },
      { id: 'NASDAQ', value: 24026.11, change: 200.07, change_percent: 0.84, observed_at: '2026-12-08T17:15:59-05:00', is_closed: true },
    ] })
    vi.mocked(api.trends).mockResolvedValueOnce({ items: [
      { kind: 'POPULAR', rank: 1, previous_rank: 3, movement: 'UP', story: story('t1', '많이 본 기사') },
    ] })
    renderFeed('/')

    const rail = await screen.findByRole('complementary', { name: '오늘의 브리핑' })
    expect(await within(rail).findByText('5°')).toBeInTheDocument()
    expect(within(rail).getByText('서울 · 흐림')).toBeInTheDocument()
    const kospi = await within(rail).findByRole('link', { name: /KOSPI/ })
    expect(kospi).toHaveTextContent('5,260.88')
    expect(kospi).toHaveTextContent('▼ -1.27%')
    expect(within(rail).getByRole('link', { name: /NASDAQ/ })).toHaveTextContent('▲ +0.84%')
    expect(within(rail).getByText('원·달러').parentElement).toHaveTextContent('—')
    expect(within(rail).getByRole('link', { name: /많이 본 기사/ })).toHaveAttribute('href', '/articles/t1')
    expect(within(rail).getByLabelText('순위 상승')).toHaveTextContent('▲2')
  })

  it('offers 전체 뉴스 and each section as tabs, and asks for every section when none is chosen', async () => {
    renderFeed('/')
    await waitFor(() => expect(api.stories).toHaveBeenCalledWith(
      'test-token', expect.objectContaining({ category: undefined, scope: 'ALL' }),
    ))
    expect(screen.getByRole('link', { name: '전체 뉴스' })).toHaveAttribute('aria-current', 'page')
    expect(screen.getByRole('link', { name: '정치' })).toHaveAttribute('href', '/?category=POLITICS')
    expect(screen.getByRole('link', { name: '경제' })).toHaveAttribute('href', '/?category=ECONOMY')
    expect(screen.queryByLabelText('검색 필터')).not.toBeInTheDocument()
  })

  it('requests the followed outlets only when 구독 is selected', async () => {
    const user = userEvent.setup()
    renderFeed()
    await waitFor(() => expect(api.stories).toHaveBeenCalled())
    vi.mocked(api.stories).mockClear()

    await user.click(await screen.findByRole('button', { name: '구독 · 1곳' }))

    await waitFor(() => expect(api.stories).toHaveBeenCalledWith(
      'test-token', expect.objectContaining({ scope: 'FOLLOWING' }),
    ))
    expect(screen.getByLabelText('location-search')).toHaveTextContent('scope=following')
    expect(screen.getByRole('link', { name: '사회' })).toHaveAttribute('href', '/?category=SOCIETY&scope=following')
  })

  it('distinguishes an empty follow set from a followed section with no stories', async () => {
    const user = userEvent.setup()
    vi.mocked(api.publishers).mockResolvedValueOnce([
      { code: 'yna', name: 'Yonhap News', logo_url: '', is_followed: false },
    ])
    const first = renderFeed()
    await user.click(screen.getByRole('button', { name: '구독' }))
    expect(await screen.findByText('구독한 언론사가 없어요')).toBeInTheDocument()
    first.unmount()

    renderFeed()
    await user.click(await screen.findByRole('button', { name: '구독 · 1곳' }))
    expect(await screen.findByText('이 분야에는 구독한 언론사의 새 기사가 없어요.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: '최신 기사 보기' })).toBeInTheDocument()
  })

  it('keeps IME input local and searches only after composition ends', async () => {
    renderFeed()
    const input = screen.getByRole('searchbox', { name: '기사 검색' })
    await waitFor(() => expect(api.stories).toHaveBeenCalled())

    fireEvent.compositionStart(input)
    fireEvent.change(input, { target: { value: 'ㅈ' } })
    fireEvent.change(input, { target: { value: '중수청' } })

    await new Promise((resolve) => window.setTimeout(resolve, 350))
    expect(api.articles).not.toHaveBeenCalledWith('test-token', expect.objectContaining({ query: expect.anything() }))
    expect(screen.getByLabelText('location-search')).not.toHaveTextContent('q=')

    fireEvent.compositionEnd(input, { data: '중수청' })

    await waitFor(() => expect(api.articles).toHaveBeenCalledWith(
      'test-token',
      expect.objectContaining({ query: '중수청', scope: 'ALL', category: undefined }),
    ), { timeout: 1000 })
    expect(screen.getByLabelText('location-search')).toHaveTextContent('?category=POLITICS')
  })

  it('searches the full corpus even when 구독 is selected', async () => {
    renderFeed('/?category=POLITICS&scope=following')
    fireEvent.change(screen.getByRole('searchbox', { name: '기사 검색' }), { target: { value: '중수청' } })

    await waitFor(() => expect(api.articles).toHaveBeenLastCalledWith(
      'test-token',
      expect.objectContaining({ scope: 'ALL', query: '중수청' }),
    ), { timeout: 1000 })
  })

  it('filters search results by section without changing feed navigation', async () => {
    vi.mocked(api.articles).mockImplementation(async (_token, options) => {
      if (options.category === 'SOCIETY') return { items: [summary('society-1', '사회 검색 결과', { category: 'SOCIETY', search_excerpt: '사회 본문 발췌' })], next_cursor: null }
      return {
        items: [
          summary('politics-1', '정치 검색 결과'),
          summary('society-1', '사회 검색 결과', { category: 'SOCIETY' }),
        ],
        next_cursor: null,
      }
    })

    renderFeed('/?category=POLITICS&scope=following')
    fireEvent.change(screen.getByRole('searchbox', { name: '기사 검색' }), { target: { value: '공통 검색어' } })

    expect(await screen.findByText('정치 검색 결과')).toBeInTheDocument()
    expect(screen.getByLabelText('검색 필터')).toHaveTextContent('전체정치사회경제')
    expect(screen.getByText('Yonhap News · 정치')).toBeInTheDocument()

    fireEvent.click(screen.getByRole('button', { name: '사회' }))
    expect(await screen.findByText('사회 본문 발췌')).toBeInTheDocument()
    expect(screen.queryByText('정치 검색 결과')).not.toBeInTheDocument()
    expect(api.articles).toHaveBeenCalledWith('test-token', expect.objectContaining({
      category: 'SOCIETY', scope: 'ALL', query: '공통 검색어',
    }))
    expect(screen.getByLabelText('location-search')).toHaveTextContent('category=POLITICS')
    expect(screen.getByLabelText('location-search')).toHaveTextContent('scope=following')
  })

  it('retries a failed search filter and points an empty filter back to all results', async () => {
    let attempts = 0
    vi.mocked(api.articles).mockImplementation(async (_token, options) => {
      if (options.category === 'POLITICS' && attempts++ === 0) throw new Error('offline')
      if (options.category === 'POLITICS') return { items: [summary('p', '재시도한 정치 결과')], next_cursor: null }
      if (options.category === 'ECONOMY') return { items: [], next_cursor: null }
      return { items: [summary('s', '전체 결과', { category: 'SOCIETY' })], next_cursor: null }
    })
    const user = userEvent.setup()
    renderFeed()
    fireEvent.change(screen.getByRole('searchbox', { name: '기사 검색' }), { target: { value: '분야별 오류' } })

    expect(await screen.findByText('전체 결과')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '정치' }))
    expect(await screen.findByText('검색 결과를 불러오지 못했어요')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '다시 시도' }))
    expect(await screen.findByText('재시도한 정치 결과')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: '경제' }))
    expect(await screen.findByText('경제 분야에는 일치하는 기사가 없어요.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '전체 검색 결과 보기' }))
    expect(screen.getByRole('button', { name: '전체' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('resets the search filter when the query changes and shows a plain message for no results', async () => {
    const user = userEvent.setup()
    renderFeed()
    const input = screen.getByRole('searchbox', { name: '기사 검색' })

    await user.type(input, '없는 기사')
    expect(await screen.findByText('검색 결과가 없어요')).toBeInTheDocument()
    expect(screen.getByText('‘없는 기사’와 일치하는 기사를 찾지 못했어요. 다른 검색어나 맞춤법을 확인해 보세요.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: '사회' }))
    expect(screen.getByRole('button', { name: '사회' })).toHaveAttribute('aria-pressed', 'true')

    await user.clear(input)
    await user.type(input, '새 검색어')
    await waitFor(() => expect(screen.getByRole('button', { name: '전체' })).toHaveAttribute('aria-pressed', 'true'))
  })

  it('saves source preferences explicitly from the manager', async () => {
    const user = userEvent.setup()
    renderFeed()

    await user.click(screen.getByRole('button', { name: '언론사 관리' }))
    await user.click(await screen.findByRole('checkbox', { name: 'Yonhap News' }))
    await user.click(screen.getByRole('button', { name: '저장' }))

    await waitFor(() => expect(api.replaceFollowedPublishers).toHaveBeenCalledWith('test-token', ['mbc', 'yna']))
  })

  it('discards a cancelled draft and keeps the editor open after a failed save', async () => {
    const user = userEvent.setup()
    renderFeed()

    await user.click(screen.getByRole('button', { name: '언론사 관리' }))
    await user.click(await screen.findByRole('checkbox', { name: 'Yonhap News' }))
    await user.click(screen.getByRole('button', { name: '취소' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: '언론사 관리' }))
    expect(screen.getByRole('checkbox', { name: 'Yonhap News' })).not.toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'MBC' })).toBeChecked()

    vi.mocked(api.replaceFollowedPublishers).mockRejectedValueOnce(new Error('offline'))
    await user.click(screen.getByRole('checkbox', { name: 'Yonhap News' }))
    await user.click(screen.getByRole('button', { name: '저장' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('저장하지 못했어요')
    expect(screen.getByRole('dialog')).toBeInTheDocument()
  })
})
