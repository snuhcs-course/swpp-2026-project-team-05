import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { api } from '../lib/api'
import type { Analysis, ArticleDetail, EconomicLens, Finding, FrameLens } from '../lib/types'
import { ArticlePage } from './ArticlePage'

vi.mock('../auth/useAuth', () => ({
  useAuth: () => ({
    session: {
      token: 'test-token',
      user: { id: 'user-1', username: 'reader', email: 'reader@example.com', is_developer: false },
    },
    logout: vi.fn(),
  }),
}))

vi.mock('../lib/api', () => ({
  api: {
    article: vi.fn(),
    analysis: vi.fn(),
    saveArticle: vi.fn(),
    removeSavedArticle: vi.fn(),
    reactions: vi.fn(),
    setReaction: vi.fn(),
    recordView: vi.fn(),
  },
}))

const counts = { RECOMMEND: 0, LIKE: 3, MOVED: 0, ANGRY: 12_345, SAD: 0 }

const article: ArticleDetail = {
  id: 'source-1',
  publisher: { code: 'source', name: 'Source News', logo_url: '' },
  title: 'A reviewed headline',
  body: 'Evaluative wording appears here. Another framing appears here.',
  original_url: 'https://example.com/source',
  content_hash: 'source-hash',
  category: 'POLITICS',
  published_at: '2026-11-02T10:00:00+09:00',
  analysis_state: 'READY',
  is_saved: false,
}

function comparison(articleId: string, publisher: string, title: string, phrase = 'measured wording') {
  const sentence = `The other article uses ${phrase}.`
  return {
    article_id: articleId,
    publisher: { code: articleId, name: publisher, logo_url: '' },
    title,
    published_at: '2026-11-02T11:00:00+09:00',
    original_url: `https://example.com/${articleId}`,
    body: sentence,
    evidence: [{
      scope: 'BODY' as const,
      sentence: { start: 0, end: Array.from(sentence).length, text: sentence },
      marker: { start_in_sentence: 23, end_in_sentence: 23 + Array.from(phrase).length, text: phrase },
      target_owner: 'REPORTER',
      target_speaker_label: '',
      comparison_summary: '평가·감정이 담긴 표현: The outlets characterize the same event differently.',
    }],
  }
}

const findings: Finding[] = [
  {
    id: 'finding-1',
    categories: ['E'],
    source: {
      scope: 'BODY',
      sentence: { start: 0, end: 32, text: 'Evaluative wording appears here.' },
      marker: { start_in_sentence: 0, end_in_sentence: 18, text: 'Evaluative wording' },
    },
    explanation: 'The wording carries an evaluation.',
    comparison_overview: 'Source News, Yonhap News, and MBC frame the same event with different levels of force.',
    comparison_articles: [
      comparison('comparison-1', 'Yonhap News', 'Yonhap comparison'),
      comparison('comparison-2', 'MBC', 'MBC comparison', 'calm wording'),
    ],
  },
  {
    id: 'finding-2',
    categories: ['C'],
    source: {
      scope: 'BODY',
      sentence: { start: 33, end: 62, text: 'Another framing appears here.' },
      marker: { start_in_sentence: 0, end_in_sentence: 15, text: 'Another framing' },
    },
    explanation: 'The action is characterized rather than simply reported.',
    comparison_overview: 'Source News and KBS characterize the same action differently.',
    comparison_articles: [comparison('comparison-3', 'KBS', 'KBS comparison')],
  },
]

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  return render(
    <QueryClientProvider client={client}>
      <MemoryRouter initialEntries={['/articles/source-1']}>
        <Routes>
          <Route path="/articles/:id" element={<ArticlePage />} />
        </Routes>
      </MemoryRouter>
    </QueryClientProvider>,
  )
}

describe('ArticlePage comparison rail', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.reactions).mockResolvedValue({ article_id: 'source-1', counts, my_reaction: null })
    vi.mocked(api.recordView).mockResolvedValue(undefined)
    vi.mocked(api.article).mockResolvedValue(article)
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY',
      version: 'test',
      source_content_hash: 'source-hash',
      findings,
    } satisfies Analysis)
  })

  it('shows the reaction counts after the body and toggles the reader\'s reaction', async () => {
    const user = userEvent.setup()
    vi.mocked(api.setReaction).mockResolvedValue({ article_id: 'source-1', counts: { ...counts, LIKE: 4 }, my_reaction: 'LIKE' })
    renderPage()
    const like = await screen.findByRole('button', { name: '좋아요, 3명' })
    expect(screen.getByRole('button', { name: '화나요, 12345명' })).toHaveTextContent('1.2만')
    await user.click(like)
    expect(api.setReaction).toHaveBeenCalledWith('test-token', 'source-1', 'LIKE')
    expect(await screen.findByRole('button', { name: '좋아요, 4명' })).toHaveAttribute('aria-pressed', 'true')
  })

  it('does not show findings from another version of the article body', async () => {
    vi.mocked(api.article).mockResolvedValue({ ...article, content_hash: 'updated-body' })
    renderPage()
    expect(await screen.findByText(article.title)).toBeInTheDocument()
    expect(await screen.findByText('아직 표시할 표현 분석이 없어요.')).toBeInTheDocument()
    expect(screen.queryByText('표현 1 / 2')).not.toBeInTheDocument()
    expect(screen.queryByTestId('comparison-current-reference')).not.toBeInTheDocument()
  })

  it('formats confirmed summaries and captions without losing finding actions', async () => {
    const user = userEvent.setup()
    vi.mocked(api.article).mockResolvedValue({ ...article, body_formatting: [
      { kind: 'SUMMARY', start: 0, end: 31 },
      { kind: 'CAPTION', start: 32, end: Array.from(article.body).length },
    ] })
    const { container } = renderPage()
    expect(await screen.findByText('표현 1 / 2')).toBeInTheDocument()
    const caption = container.querySelector('button[data-body-kind="CAPTION"]')!
    expect(caption).toHaveTextContent('Another framing')
    expect(container.querySelector('[data-body-kind="SUMMARY"]')).toBeInTheDocument()
    await user.click(caption)
    expect(screen.getByText('표현 2 / 2')).toBeInTheDocument()
    expect(screen.getByText('행위를 규정하는 표현')).toBeInTheDocument()
  })

  it('lists the other outlets\' wordings, opens one in place and steps through the findings', async () => {
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByText('표현 1 / 2')).toBeInTheDocument()
    const reference = screen.getByTestId('comparison-current-reference')
    expect(within(reference).getByText('Source News · 현재 기사')).toBeInTheDocument()
    expect(within(reference).getByText('“Evaluative wording”')).toBeInTheDocument()
    expect(screen.getByRole('region', { name: '평가·감정이 담긴 표현' })).toHaveTextContent('2곳')

    const mbc = screen.getByRole('button', { name: 'MBC: calm wording' })
    expect(mbc).toHaveAttribute('aria-expanded', 'false')
    await user.click(mbc)
    expect(mbc).toHaveAttribute('aria-expanded', 'true')
    const detail = screen.getByTestId('comparison-inline-detail')
    expect(within(detail).getByText('calm wording', { selector: 'mark' })).toBeInTheDocument()
    expect(within(detail).getByText('The outlets characterize the same event differently.')).toBeInTheDocument()
    expect(within(detail).getByText('MBC comparison')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: '다음 표현' }))
    expect(screen.getByText('표현 2 / 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'KBS: measured wording' })).toBeInTheDocument()
    expect(screen.queryByTestId('comparison-inline-detail')).not.toBeInTheDocument()
  })

  it('hides the highlights when the analysis is turned off', async () => {
    const user = userEvent.setup()
    const { container } = renderPage()
    await screen.findByText('표현 1 / 2')
    expect(container.querySelectorAll('button[data-finding-id]')).toHaveLength(2)
    await user.click(screen.getByRole('button', { name: /표현 분석/ }))
    expect(container.querySelectorAll('button[data-finding-id]')).toHaveLength(0)
    expect(container.querySelector('.article-body')).toHaveTextContent('Evaluative wording')
  })

  it('opens the comparison as a closable sheet when a phrase is tapped on a phone', async () => {
    const user = userEvent.setup()
    const matchMedia = vi.fn((query: string) => ({ matches: query.includes('max-width'), media: query }) as MediaQueryList)
    vi.stubGlobal('matchMedia', matchMedia)
    try {
      const { container } = renderPage()
      await screen.findByText('표현 1 / 2')
      expect(screen.queryByRole('button', { name: '비교 닫기' })).not.toBeInTheDocument()
      await user.click(container.querySelector('button[data-finding-id="finding-2"]')!)
      expect(screen.getByText('표현 2 / 2')).toBeInTheDocument()
      expect(screen.getByRole('complementary', { name: '다른 보도와 비교' })).toHaveClass('max-lg:fixed')
      await user.click(screen.getByRole('button', { name: '비교 닫기' }))
      expect(screen.queryByRole('button', { name: '비교 닫기' })).not.toBeInTheDocument()
      expect(screen.getByRole('complementary', { name: '다른 보도와 비교' })).not.toHaveClass('max-lg:fixed')
    } finally {
      vi.unstubAllGlobals()
    }
  })
})

describe('ArticlePage economic lens', () => {
  const body = '금리를 내렸다. 집값엔 큰 영향을 주지 않을 것이란 평가다. 소비가 살아날 것이라는 기대도 나온다.'
  const limited = '집값엔 큰 영향을 주지 않을 것이란 평가다.'
  const hopeful = '소비가 살아날 것이라는 기대도 나온다.'
  const at = (text: string) => ({ scope: 'BODY' as const, start: body.indexOf(text), end: body.indexOf(text) + text.length, text })
  const economy: ArticleDetail = { ...article, category: 'ECONOMY', title: '집값 또 오르나', body }
  const yna = { code: 'yna', name: '연합뉴스', logo_url: '' }
  const newsis = { code: 'newsis', name: '뉴시스', logo_url: '' }
  const lens: EconomicLens = {
    event: '한은, 기준금리 2.50%로 0.25%p 인하',
    views: [
      { channels: ['housing'], stance: 'LIMITED', direction: null, phrase: '집값엔 큰 영향을 주지 않을 것', sentence: at(limited) },
      { channels: ['macro_growth'], stance: 'OPTIMISM', direction: null, phrase: '소비가 살아날 것이라는 기대', sentence: at(hopeful) },
    ],
    others: [
      { article_id: 'yna-1', publisher: yna, title: '한은 기준금리 인하', views: [{
        channels: ['housing', 'household_credit'], stance: 'CONCERN', direction: null, phrase: '집값과 가계부채만 자극할 것이라는 우려',
        sentence: { scope: 'BODY', start: 0, end: 26, text: '집값과 가계부채만 자극할 것이라는 우려도 있다.' },
      }] },
      { article_id: 'newsis-1', publisher: newsis, title: '코스피 상승', views: [{
        channels: ['capital_market'], stance: 'OBSERVED', direction: 'UP', phrase: '코스피 상승',
        sentence: { scope: 'TITLE', start: 0, end: 6, text: '코스피 상승' },
      }] },
    ],
  }

  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.article).mockResolvedValue(economy)
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY', version: 'test', source_content_hash: 'source-hash', findings: [], economic: lens,
    } satisfies Analysis)
  })

  it('shows the event and this article\'s view in its own words, without a table of the other outlets', async () => {
    renderPage()

    const header = await screen.findByRole('region', { name: '경제 관점' })
    expect(within(header).getByText('한은, 기준금리 2.50%로 0.25%p 인하')).toBeInTheDocument()
    expect(within(header).getByText('“집값엔 큰 영향을 주지 않을 것”')).toBeInTheDocument()
    expect(within(header).getByText('제한적')).toBeInTheDocument()
    expect(within(header).getByText('기대')).toBeInTheDocument()

    expect(screen.getByText('집값엔 큰 영향을 주지 않을 것', { selector: '[data-economic-view="phrase"]' })).toBeInTheDocument()
    expect(screen.getByText('이란 평가다.', { selector: '[data-economic-view="sentence"]' })).toBeInTheDocument()
    expect(screen.getByText('분석은 완료되었지만 현재 표시할 표현 특징을 확인하지 못했어요.')).toBeInTheDocument()
    expect(screen.queryByText('“집값과 가계부채만 자극할 것이라는 우려”')).not.toBeInTheDocument()
  })

  it('shows the view card on top and the economic lens inside it when the economy article has one', async () => {
    const user = userEvent.setup()
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY', version: 'test', source_content_hash: 'source-hash', findings: [], economic: lens,
      view_card: {
        sentence: '금리 인하에 대해 집값 자극 우려에 초점을 뒀어요.', others: [{ label: '우려를 앞세움', count: 1 }],
        groups: [{ side: 'against', title: '우려를 앞세운 기사', items: [{ label: '우려를 앞세움', articles: [
          { article_id: 'yna-1', publisher: yna },
        ] }] }],
      },
    } satisfies Analysis)
    renderPage()

    const card = await screen.findByRole('region', { name: '이 기사의 시각' })
    expect(within(card).getByText('금리 인하에 대해 집값 자극 우려에 초점을 뒀어요.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: '경제 관점' })).not.toBeInTheDocument()
    expect(screen.queryByText('집값엔 큰 영향을 주지 않을 것', { selector: '[data-economic-view="phrase"]' }))
      .not.toBeInTheDocument()

    await user.click(within(card).getByRole('button', { name: /다른 보도 1곳/ }))
    expect(within(card).getByText('우려를 앞세운 기사')).toBeInTheDocument()
    expect(within(card).getByRole('link', { name: '연합뉴스 기사 열기' })).toHaveAttribute('href', '/articles/yna-1')
    expect(within(card).getByRole('region', { name: '경제 관점' })).toBeInTheDocument()
  })

  it('shows no economic lens for an article without one', async () => {
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'NOT_STARTED', version: 'test', source_content_hash: 'source-hash', findings: [], economic: null,
    } satisfies Analysis)
    renderPage()
    expect(await screen.findByText('아직 표시할 표현 분석이 없어요.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: '경제 관점' })).not.toBeInTheDocument()
  })
})

describe('ArticlePage comparison navigation', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.article).mockImplementation(async (_token, id) => {
      if (id === 'comparison-2') {
        return {
          id,
          publisher: { code: 'comparison-2', name: 'MBC', logo_url: '' },
          title: 'MBC comparison',
          body: 'The other article uses calm wording.',
          original_url: 'https://example.com/comparison-2',
          content_hash: 'comparison-hash',
          category: 'POLITICS',
          published_at: '2026-11-02T11:00:00+09:00',
          analysis_state: 'READY',
          is_saved: false,
        }
      }
      return article
    })
    vi.mocked(api.analysis).mockImplementation(async (_token, id) => ({
      state: 'READY',
      version: 'test',
      source_content_hash: id === 'comparison-2' ? 'comparison-hash' : 'source-hash',
      findings: id === 'comparison-2' ? [] : findings,
    }))
  })

  it('opens a comparison target in Reader context and returns to its source', async () => {
    const user = userEvent.setup()
    renderPage()

    await screen.findByText('표현 1 / 2')
    await user.click(screen.getByRole('button', { name: 'MBC: calm wording' }))
    await user.click(screen.getByRole('link', { name: /이 기사 읽기/ }))

    expect(await screen.findByText('비교에서 연 기사예요. 비교한 문장을 본문에 표시했어요.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /원래 기사로/ })).toBeInTheDocument()
    expect(screen.getByText('calm wording')).toHaveAttribute('data-comparison-context', 'true')
    expect(screen.getByRole('button', { name: '기사 저장' })).toBeInTheDocument()
    expect(screen.getByText('이 기사의 별도 표현 분석은 없어요.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: /원래 기사로/ }))
    expect(await screen.findByText('A reviewed headline')).toBeInTheDocument()
    expect(screen.getByText('표현 1 / 2')).toBeInTheDocument()
  })
})

describe('ArticlePage frame and issue view', () => {
  const body = '국회가 법안을 강행 처리했다. 야당은 반발했다.'
  const sentence = '국회가 법안을 강행 처리했다.'
  const b = { code: 'b', name: '나일보', logo_url: '' }
  const c = { code: 'c', name: '다방송', logo_url: '' }
  const frame: FrameLens = {
    event: '국회, 법안 통과',
    frame: '정치',
    sentence: { scope: 'BODY', start: 0, end: sentence.length, text: sentence },
    front: { kind: 'voices', voices: [{ speaker: '야당', quote: '야당은 반발했다' }] },
    others: [{ article_id: 'b-1', publisher: b, title: '법안 통과', frame: '정책 평가', sentence: '국회가 법안을 통과시켰다.',
      positions: [{ issue: '법안 처리 절차는 정당했나?', position: '정상 처리' }] }],
    issues: [{
      question: '법안 처리 절차는 정당했나?', kind: 'contested',
      own: { covered: true, fact_only: false, position: '일방 처리' },
      positions: [{ label: '일방 처리', is_own: true, outlets: [] },
        { label: '정상 처리', is_own: false, outlets: [{ article_id: 'b-1', publisher: b, voice: '여당' }] }],
      fact_only_outlets: [{ article_id: 'c-1', publisher: c }],
      wordings: [{ left: { article_id: 'source-1', publisher: article.publisher, phrase: '강행 처리했다' },
        right: { article_id: 'b-1', publisher: b, phrase: '통과시켰다' }, code: 'C',
        explanation: '같은 행위를 서술하면서 Source News 쪽이 더 센 말을 골랐습니다.' }],
    }, {
      question: '야당의 필리버스터는 적절했나?', kind: 'one_side',
      own: { covered: false, fact_only: false, position: null },
      positions: [{ label: '정당한 저항', is_own: false, outlets: [{ article_id: 'c-1', publisher: c }] }],
      fact_only_outlets: [], wordings: [],
    }, {
      question: '표결은 언제 열렸나?', kind: 'common_fact',
      own: { covered: false, fact_only: false, position: null },
      positions: [], fact_only_outlets: [{ article_id: 'b-1', publisher: b }], wordings: [],
    }],
    facts: [{ label: '국회가 법안을 처리했다', outlets: 3, wordings: [] }],
  }

  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.article).mockResolvedValue({ ...article, body })
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY', version: 'test', source_content_hash: 'source-hash', findings: [], economic: null, frame,
    } satisfies Analysis)
  })

  it('shows the event and this article\'s frame on top and the issues across outlets at the bottom', async () => {
    renderPage()

    const header = await screen.findByRole('region', { name: '프레임' })
    expect(within(header).getByText('국회, 법안 통과')).toBeInTheDocument()
    expect(within(header).getByText('야당')).toBeInTheDocument()
    expect(within(header).getByText('“야당은 반발했다”')).toBeInTheDocument()
    expect(within(header).queryByText(`“${sentence}”`)).not.toBeInTheDocument()

    const issues = screen.getByRole('region', { name: '다른 언론은 이 사건을 어떻게 볼까' })
    expect(within(issues).getAllByRole('heading', { level: 3 }).map((h) => h.textContent))
      .toEqual(['법안 처리 절차는 정당했나?', '야당의 필리버스터는 적절했나?'])  // an issue nobody takes a side on is left out
    const own = within(issues).getByText('이 기사')
    expect(own.parentElement).toHaveTextContent('일방 처리')
    expect(within(issues).getByRole('link', { name: '나일보' })).toHaveAttribute('href', '/articles/b-1')
    expect(within(issues).getByText('(여당)')).toBeInTheDocument()
    expect(within(issues).getAllByRole('link', { name: '다방송' })[0]).toHaveAttribute('href', '/articles/c-1')
    expect(within(issues).getByText(/사실만 전함/)).toBeInTheDocument()
    for (const gone of ['“통과시켰다”', '국회가 법안을 처리했다']) {
      expect(within(issues).queryByText(gone)).not.toBeInTheDocument()
    }
  })

  it('keeps the economic lens on top for an economy article and lists the issues under another title', async () => {
    const lens: EconomicLens = { event: '가계빚 증가폭 둔화', views: [], others: [] }
    vi.mocked(api.article).mockResolvedValue({ ...article, body, category: 'ECONOMY' })
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY', version: 'test', source_content_hash: 'source-hash', findings: [], economic: lens, frame,
    } satisfies Analysis)
    renderPage()

    expect(await screen.findByRole('region', { name: '경제 관점' })).toBeInTheDocument()
    expect(screen.getByText('이 기사에서는 시각을 읽어내지 못했어요.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: '프레임' })).not.toBeInTheDocument()
    const issues = screen.getByRole('region', { name: '쟁점별로 본 다른 보도' })
    expect(within(issues).getByText('법안 처리 절차는 정당했나?')).toBeInTheDocument()
  })
})
