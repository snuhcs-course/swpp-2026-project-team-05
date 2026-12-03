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
  },
}))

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

function comparison(articleId: string, publisher: string, title: string) {
  return {
    article_id: articleId,
    publisher: { code: articleId, name: publisher, logo_url: '' },
    title,
    published_at: '2026-11-02T11:00:00+09:00',
    original_url: `https://example.com/${articleId}`,
    body: 'The other article uses measured wording.',
    evidence: [{
      scope: 'BODY' as const,
      sentence: { start: 0, end: 40, text: 'The other article uses measured wording.' },
      marker: { start_in_sentence: 23, end_in_sentence: 39, text: 'measured wording' },
      target_owner: 'REPORTER',
      target_speaker_label: '',
      comparison_summary: 'The outlets characterize the same event differently.',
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
      comparison('comparison-2', 'MBC', 'MBC comparison'),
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

describe('ArticlePage analysis rail', () => {
  it('does not show findings from another version of the article body', async () => {
    vi.mocked(api.article).mockResolvedValue({ ...article, content_hash: 'updated-body' })
    renderPage()
    expect(await screen.findByText(article.title)).toBeInTheDocument()
    expect(await screen.findByText('Analysis for this version is unavailable.')).toBeInTheDocument()
    expect(screen.queryByText('Finding 1 of 2')).not.toBeInTheDocument()
    expect(screen.queryByText(findings[0].comparison_overview)).not.toBeInTheDocument()
  })
  beforeEach(() => {
    vi.clearAllMocks()
    vi.mocked(api.article).mockResolvedValue(article)
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY',
      version: 'test',
      source_content_hash: 'source-hash',
      findings,
    } satisfies Analysis)
  })

  it('formats confirmed summaries and captions without losing finding actions', async () => {
    const user = userEvent.setup()
    vi.mocked(api.article).mockResolvedValue({ ...article, body_formatting: [
      { kind: 'SUMMARY', start: 0, end: 31 },
      { kind: 'CAPTION', start: 32, end: Array.from(article.body).length },
    ] })
    const { container } = renderPage()
    expect(await screen.findByText('Finding 1 of 2')).toBeInTheDocument()
    const summary = container.querySelector('button[data-body-kind="SUMMARY"]')!
    expect(summary).toHaveTextContent('Evaluative wording')
    expect(container.querySelector('[data-body-kind="CAPTION"]')).toBeInTheDocument()
    await user.click(summary)
    expect(screen.getByText('Evaluation or emotion')).toBeInTheDocument()
    expect(container.querySelector('.article-body')).toHaveTextContent('Another framing')
  })

  it('separates finding navigation from named comparison sources', async () => {
    const user = userEvent.setup()
    renderPage()

    expect(await screen.findByText('Finding 1 of 2')).toBeInTheDocument()
    expect(screen.getByText('Evaluation or emotion')).toBeInTheDocument()
    expect(screen.queryByText('E')).not.toBeInTheDocument()
    expect(screen.queryByText('1 / 2')).not.toBeInTheDocument()
    expect(screen.getAllByText(findings[0].comparison_overview)).toHaveLength(1)
    expect(screen.queryByText('The outlets characterize the same event differently.')).not.toBeInTheDocument()

    const yonhap = screen.getByRole('tab', { name: 'Yonhap News' })
    const mbc = screen.getByRole('tab', { name: 'MBC' })
    expect(yonhap).toHaveAttribute('aria-selected', 'true')
    await user.click(mbc)
    expect(mbc).toHaveAttribute('aria-selected', 'true')
    expect(screen.getByText('MBC comparison')).toBeInTheDocument()
    expect(screen.getAllByText('MBC')).toHaveLength(1)
    expect(screen.getAllByText(findings[0].comparison_overview)).toHaveLength(1)

    await user.click(screen.getByRole('button', { name: 'Next finding' }))
    expect(screen.getByText('Finding 2 of 2')).toBeInTheDocument()
    expect(screen.getByText('Action characterization')).toBeInTheDocument()
    const singleSource = screen.getByRole('tab', { name: 'KBS' })
    expect(singleSource).toHaveAttribute('aria-selected', 'true')
    expect(screen.getAllByText('KBS')).toHaveLength(1)
    expect(screen.getByText('1 source')).toBeInTheDocument()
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

    const header = await screen.findByRole('region', { name: 'Economic lens' })
    expect(within(header).getByText('한은, 기준금리 2.50%로 0.25%p 인하')).toBeInTheDocument()
    expect(within(header).getByText('«집값엔 큰 영향을 주지 않을 것»')).toBeInTheDocument()
    expect(within(header).getByText('Limited effect')).toBeInTheDocument()
    expect(within(header).getByText('Optimism')).toBeInTheDocument()

    const phrase = screen.getByText('집값엔 큰 영향을 주지 않을 것', { selector: '[data-economic-view="phrase"]' })
    expect(phrase).toHaveClass('decoration-teal-700')
    expect(screen.getByText('이란 평가다.', { selector: '[data-economic-view="sentence"]' })).toHaveClass('decoration-teal-500')

    expect(screen.queryByRole('region', { name: 'How other outlets see this event' })).not.toBeInTheDocument()
    expect(screen.queryByText('«집값과 가계부채만 자극할 것이라는 우려»')).not.toBeInTheDocument()
  })

  it('shows the view card in place of the economic lens when the economy article has one', async () => {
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
    expect(screen.queryByRole('region', { name: 'Economic lens' })).not.toBeInTheDocument()
    expect(screen.queryByText('집값엔 큰 영향을 주지 않을 것', { selector: '[data-economic-view="phrase"]' }))
      .not.toBeInTheDocument()
  })

  it('shows no economic lens for an article without one', async () => {
    vi.mocked(api.analysis).mockResolvedValue({
      state: 'READY', version: 'test', source_content_hash: 'source-hash', findings: [], economic: null,
    } satisfies Analysis)
    renderPage()
    expect(await screen.findByText('No findings are available yet.')).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Economic lens' })).not.toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'How other outlets see this event' })).not.toBeInTheDocument()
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
          body: 'The other article uses measured wording.',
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

    await screen.findByText('Finding 1 of 2')
    await user.click(screen.getByRole('tab', { name: 'MBC' }))
    await user.click(screen.getByRole('link', { name: 'Read full article' }))

    expect(await screen.findByText('Opened from comparison')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Back to source article' })).toBeInTheDocument()
    expect(screen.getByText('measured wording')).toHaveClass('bg-violet-100')
    expect(screen.getByRole('button', { name: 'Save article' })).toBeInTheDocument()
    expect(screen.getByText('No standalone findings for this article.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Back to source article' }))
    expect(await screen.findByText('A reviewed headline')).toBeInTheDocument()
    expect(screen.getByText('Finding 1 of 2')).toBeInTheDocument()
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

    const header = await screen.findByRole('region', { name: 'Frame' })
    expect(within(header).getByText('국회, 법안 통과')).toBeInTheDocument()
    expect(within(header).getByText('야당')).toBeInTheDocument()
    expect(within(header).getByText('«야당은 반발했다»')).toBeInTheDocument()
    expect(within(header).queryByText(`«${sentence}»`)).not.toBeInTheDocument()

    const issues = screen.getByRole('region', { name: 'How other outlets see this event' })
    expect(within(issues).getAllByRole('heading', { level: 3 }).map((h) => h.textContent))
      .toEqual(['법안 처리 절차는 정당했나?', '야당의 필리버스터는 적절했나?'])  // an issue nobody takes a side on is left out
    const own = within(issues).getByText('This article')
    expect(own.parentElement).toHaveTextContent('일방 처리')
    expect(within(issues).getByRole('link', { name: '나일보' })).toHaveAttribute('href', '/articles/b-1')
    expect(within(issues).getByText('(여당)')).toBeInTheDocument()
    expect(within(issues).getAllByRole('link', { name: '다방송' })[0]).toHaveAttribute('href', '/articles/c-1')
    expect(within(issues).getByText(/Facts only/)).toBeInTheDocument()
    for (const gone of ['«통과시켰다»', '국회가 법안을 처리했다', 'Not covered by this article', 'Different wording']) {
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

    expect(await screen.findByRole('region', { name: 'Economic lens' })).toBeInTheDocument()
    expect(screen.queryByRole('region', { name: 'Frame' })).not.toBeInTheDocument()
    const issues = screen.getByRole('region', { name: 'Issue by issue across outlets' })
    expect(within(issues).getByText('법안 처리 절차는 정당했나?')).toBeInTheDocument()
  })
})
