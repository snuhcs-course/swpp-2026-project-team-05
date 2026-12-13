import { Bookmark } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import { useAuth } from '../auth/useAuth'
import { useSavedArticle } from '../hooks/useSavedArticle'
import { cn } from '../lib/utils'

export function SaveArticleButton({ articleId, isSaved, className }: {
  articleId: string
  isSaved: boolean
  className?: string
}) {
  const { session } = useAuth()
  const location = useLocation()
  const navigate = useNavigate()
  const mutation = useSavedArticle()
  const label = isSaved ? '저장 취소' : '기사 저장'

  return (
    <span className={cn('relative inline-flex', className)}>
      <button
        type="button"
        aria-label={label}
        title={label}
        disabled={mutation.isPending}
        onClick={(event) => {
          event.preventDefault()
          event.stopPropagation()
          if (!session) {
            navigate('/login', { state: { from: `${location.pathname}${location.search}` } })
            return
          }
          mutation.mutate({ articleId, isSaved })
        }}
        className={cn('grid size-9 place-items-center rounded-full transition-colors hover:bg-[var(--inset)] disabled:cursor-wait disabled:opacity-50',
          isSaved ? 'text-[var(--accent)]' : 'text-[var(--muted)]')}
      >
        <Bookmark size={19} fill={isSaved ? 'currentColor' : 'none'} aria-hidden="true" />
      </button>
      {mutation.isError && (
        <span className="sr-only" role="alert">저장 상태를 바꾸지 못했어요.</span>
      )}
    </span>
  )
}
