import { useState } from 'react'
import { Link, useLocation } from 'react-router-dom'
import type { ArticleSummary } from '../lib/types'
import { articleRouteState } from '../lib/navigation'
import { categoryLabel } from '../lib/utils'

/** The app's SavedArticleRow: the title over `분야 · 언론사`, with the thumbnail on the right when there is one. */
export function ArticleRow({ article }: { article: ArticleSummary }) {
  const location = useLocation()
  const routeState = articleRouteState(location.pathname, location.search)
  const [imageFailed, setImageFailed] = useState(!article.thumbnail_url)
  const meta = [categoryLabel(article.category), article.publisher.name].filter(Boolean).join(' · ')

  return (
    <Link to={`/articles/${article.id}`} state={routeState} className="group flex items-center gap-3 py-[15px]">
      <div className="min-w-0 flex-1">
        <h2 className="line-clamp-2 text-[15.5px] font-semibold leading-[22px] text-[var(--ink)] group-hover:underline group-hover:decoration-[var(--line)] group-hover:underline-offset-4">
          {article.title}
        </h2>
        <p className="mt-1.5 truncate text-[10.5px] leading-[14px] md:text-[11px] text-[var(--muted)]">{meta}</p>
        {article.search_excerpt && (
          <p className="mt-1.5 line-clamp-2 text-[13px] leading-5 text-[var(--muted)]">{article.search_excerpt}</p>
        )}
      </div>
      {!imageFailed && (
        <img
          src={article.thumbnail_url ?? ''}
          alt=""
          loading="lazy"
          onError={() => setImageFailed(true)}
          className="h-[60px] w-20 shrink-0 rounded-md bg-[var(--inset)] object-cover"
        />
      )}
    </Link>
  )
}
