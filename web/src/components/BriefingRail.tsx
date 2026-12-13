import { useQuery } from '@tanstack/react-query'
import { ChevronDown, ChevronUp } from 'lucide-react'
import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import clearIcon from '../assets/weather/clear.svg'
import cloudyIcon from '../assets/weather/cloudy.svg'
import rainIcon from '../assets/weather/rain.svg'
import snowIcon from '../assets/weather/snow.svg'
import unavailableIcon from '../assets/weather/unavailable.svg'
import { api } from '../lib/api'
import { articleRouteState } from '../lib/navigation'
import type { MarketQuote, TrendItem, WeatherSnapshot } from '../lib/types'
import { cn } from '../lib/utils'
import { RotatingHeadlines } from './RotatingHeadlines'

const WEATHER = {
  CLEAR: { label: '맑음', icon: clearIcon },
  CLOUDY: { label: '흐림', icon: cloudyIcon },
  RAIN: { label: '비', icon: rainIcon },
  SNOW: { label: '눈', icon: snowIcon },
} as const

const MARKETS: { id: MarketQuote['id']; label: string; url: string }[] = [
  { id: 'KOSPI', label: 'KOSPI', url: 'https://m.stock.naver.com/domestic/index/KOSPI' },
  { id: 'USD_KRW', label: '원·달러', url: 'https://m.stock.naver.com/marketindex/exchange/FX_USDKRW' },
  { id: 'NASDAQ', label: 'NASDAQ', url: 'https://m.stock.naver.com/worldstock/index/.IXIC' },
  { id: 'SP500', label: 'S&P 500', url: 'https://m.stock.naver.com/worldstock/index/.INX' },
]

function marketChangeLabel(change: number) {
  return change === 0 ? '0.00%' : `${change > 0 ? '+' : ''}${change.toFixed(2)}%`
}

/** The app's home briefing (android HomeBriefing.kt) and 실시간 트렌드, as a desktop side rail. */
export function BriefingRail({ token, viewerId }: { token?: string; viewerId: string }) {
  const weather = useQuery({ queryKey: ['weather'], queryFn: api.weather, staleTime: 15 * 60_000, retry: false })
  const markets = useQuery({ queryKey: ['markets'], queryFn: api.markets, staleTime: 5 * 60_000, retry: false })
  const trends = useQuery({ queryKey: ['trends', viewerId], queryFn: () => api.trends(token), staleTime: 60_000 })
  const [trendsExpanded, setTrendsExpanded] = useState(false)
  return (
    <div className="flex min-w-0 flex-col gap-7">
      <section aria-label="날씨와 시세" className="grid grid-cols-2 gap-2.5">
        <WeatherTile weather={weather.data} />
        {MARKETS.map((market) => (
          <MarketTile key={market.id} {...market} quote={markets.data?.items.find((item) => item.id === market.id)} />
        ))}
      </section>
      <section aria-labelledby="trends-title">
        <div className="mb-1 flex items-center">
          <h2 id="trends-title" className="flex-1 text-[15px] font-bold">실시간 트렌드</h2>
          {(trends.data?.items.length ?? 0) > 2 && (
            <button
              type="button"
              aria-expanded={trendsExpanded}
              aria-label={trendsExpanded ? '실시간 트렌드 접기' : '실시간 트렌드 펼치기'}
              onClick={() => setTrendsExpanded(!trendsExpanded)}
              className="inline-flex items-center gap-1 py-1.5 pl-3 text-[11px] text-[var(--muted)] hover:text-[var(--ink)]"
            >
              {trendsExpanded ? '접기' : '펼치기'}
              {trendsExpanded ? <ChevronUp size={14} /> : <ChevronDown size={14} />}
            </button>
          )}
        </div>
        {trends.isLoading ? (
          <p className="py-4 text-[13px] text-[var(--muted)]">트렌드를 불러오고 있어요</p>
        ) : trends.isError ? (
          <div className="py-3 text-[13px]">
            <p className="text-[var(--muted)]">트렌드를 불러오지 못했어요.</p>
            <button type="button" onClick={() => void trends.refetch()} className="mt-1.5 font-semibold text-[var(--accent)] hover:underline">다시 시도</button>
          </div>
        ) : !trends.data?.items.length ? (
          <p className="py-4 text-[13px] text-[var(--muted)]">표시할 뉴스가 없어요</p>
        ) : trendsExpanded ? (
          <ol>
            {trends.data.items.slice(0, 5).map((item, index) => <TrendRow key={item.story.story_key} item={item} position={index + 1} />)}
          </ol>
        ) : (
          <RotatingHeadlines items={trends.data.items.slice(0, 5)} rows={2} label="실시간 트렌드 순위" className="h-20 overflow-hidden">
            {(item, position) => <ol start={position}><TrendRow item={item} position={position} /></ol>}
          </RotatingHeadlines>
        )}
      </section>
    </div>
  )
}

function WeatherTile({ weather }: { weather?: WeatherSnapshot }) {
  const condition = weather ? WEATHER[weather.condition] : undefined
  return (
    <div className="col-span-2 flex items-center justify-between rounded-2xl bg-gradient-to-br from-[var(--weather-from)] to-[var(--weather-to)] px-4 py-3">
      <div>
        <p className="text-xs font-semibold text-[var(--ink2)]">{weather?.city ?? '서울'} · {condition?.label ?? '날씨'}</p>
        <p className="mt-0.5 text-[30px] font-semibold leading-9 tracking-[-0.04em] tabular-nums">
          {weather ? `${Math.round(weather.temperature)}°` : '—'}
        </p>
        <p className="text-[11px] text-[var(--muted)]">
          {weather ? `최고 ${Math.round(weather.maximum)}° / 최저 ${Math.round(weather.minimum)}°` : '— / —'}
          {weather && <> · <a href="https://open-meteo.com/" target="_blank" rel="noreferrer" className="hover:underline">Open-Meteo</a></>}
        </p>
      </div>
      <img src={condition?.icon ?? unavailableIcon} alt="" className="size-14" />
    </div>
  )
}

function MarketTile({ label, url, quote }: { label: string; url: string; quote?: MarketQuote }) {
  const direction = !quote || quote.change_percent === 0 ? 'flat' : quote.change_percent > 0 ? 'up' : 'down'
  const tone = direction === 'up' ? 'text-[var(--market-up)]' : direction === 'down' ? 'text-[var(--market-down)]' : 'text-[var(--muted)]'
  const body = (
    <>
      <p className="text-xs font-semibold text-[var(--ink2)]">{label}</p>
      <p className="mt-1 truncate text-lg font-semibold tracking-[-0.02em] tabular-nums">
        {quote ? quote.value.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 }) : '—'}
      </p>
      <p className={cn('mt-0.5 text-[11px] font-semibold tabular-nums', tone)}>
        {direction === 'up' && '▲ '}{direction === 'down' && '▼ '}
        {quote ? marketChangeLabel(quote.change_percent) : '—'}
        {quote?.is_closed && <span className="ml-1.5 font-normal text-[var(--muted)]">마감</span>}
      </p>
    </>
  )
  const tile = 'rounded-2xl bg-[var(--inset)] px-3.5 py-3'
  if (!quote) return <div className={tile}>{body}</div>
  return (
    <a
      href={url}
      target="_blank"
      rel="noreferrer"
      title={`${label === '원·달러' ? '은행 고시환율, ' : ''}${new Date(quote.observed_at).toLocaleString('ko-KR')} 기준`}
      className={cn(tile, 'block hover:brightness-[0.97]')}
    >
      {body}
    </a>
  )
}

function TrendRow({ item, position }: { item: TrendItem; position: number }) {
  const location = useLocation()
  const article = item.story.representative_article
  const ranked = item.kind === 'POPULAR' && item.rank != null
  const moved = ranked && item.previous_rank != null && (item.movement === 'UP' || item.movement === 'DOWN')
  return (
    <li>
      <Link
        to={`/articles/${article.id}`}
        state={articleRouteState(location.pathname, location.search)}
        className="group flex h-10 items-center gap-3 text-[13px]"
      >
        <span className="w-4 shrink-0 font-bold">{position}</span>
        <span className="min-w-0 flex-1 truncate font-medium group-hover:underline group-hover:underline-offset-4">{article.title}</span>
        {ranked && item.movement === 'NEW' && <span className="text-[9px] text-[var(--muted)]">NEW</span>}
        {moved && (
          <span className={cn('text-[10px] tabular-nums', item.movement === 'UP' ? 'text-[var(--market-up)]' : 'text-[var(--market-down)]')}
            aria-label={item.movement === 'UP' ? '순위 상승' : '순위 하락'}>
            {item.movement === 'UP' ? '▲' : '▼'}{Math.abs(item.previous_rank! - item.rank!)}
          </span>
        )}
      </Link>
    </li>
  )
}
