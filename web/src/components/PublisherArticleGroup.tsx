import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import { articleRouteState } from '../lib/navigation'
import { publisherPreviewLayout, type ArticleTeaser } from '../lib/publishers'
import { cn } from '../lib/utils'

/** A publisher's newest articles: headlines, then two photo cards (android PublisherArticleGroup). With a byline the
 * headlines take two lines and name the publisher. */
export function PublisherArticleGroup({ articles, byline, compact = false }: { articles: ArticleTeaser[]; byline?: string; compact?: boolean }) {
  const location = useLocation()
  const layout = publisherPreviewLayout(articles)
  const state = articleRouteState(location.pathname, location.search)
  return (
    <div>
      {layout.headlines.map((article, index) => (
        <div key={article.id}>
          {index > 0 && <hr className="border-[var(--line)]/65" />}
          <Link to={`/articles/${article.id}`} state={state} className={cn('group block', byline ? 'py-[13px]' : 'py-3')}>
            <span className={cn(
              'block text-[15px] leading-[22px] group-hover:underline group-hover:underline-offset-4',
              byline ? 'line-clamp-2 font-semibold' : 'truncate',
              compact && 'text-sm leading-5',
            )}>{article.title}</span>
            {byline && <span className="mt-[5px] block text-[11px] leading-4 text-[var(--muted)]">{byline}</span>}
          </Link>
        </div>
      ))}
      {layout.photos.length > 0 && (
        <div className="grid grid-cols-2 gap-3 pb-1 pt-2.5">
          {layout.photos.map((article) => <PhotoCard key={article.id} article={article} state={state} />)}
        </div>
      )}
    </div>
  )
}

function PhotoCard({ article, state }: { article: ArticleTeaser; state: ReturnType<typeof articleRouteState> }) {
  const [failed, setFailed] = useState(false)
  return (
    <Link to={`/articles/${article.id}`} state={state} className="group block">
      {!failed && (
        <img src={article.thumbnail_url ?? ''} alt="" loading="lazy" onError={() => setFailed(true)}
          className="mb-2 aspect-video w-full rounded-[7px] bg-[var(--inset)] object-cover" />
      )}
      <span className="line-clamp-2 text-[13.5px] font-medium leading-5 group-hover:underline group-hover:underline-offset-4">{article.title}</span>
    </Link>
  )
}
