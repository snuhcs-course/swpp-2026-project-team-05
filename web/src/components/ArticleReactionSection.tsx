import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { LoaderCircle } from 'lucide-react'
import { useLocation, useNavigate } from 'react-router-dom'
import angryIcon from '../assets/reactions/angry.svg'
import likeIcon from '../assets/reactions/like.svg'
import movedIcon from '../assets/reactions/moved.svg'
import recommendIcon from '../assets/reactions/recommend.svg'
import sadIcon from '../assets/reactions/sad.svg'
import { api } from '../lib/api'
import { REACTION_KINDS, type ArticleReactions, type ReactionKind } from '../lib/types'
import { cn } from '../lib/utils'

const REACTIONS: Record<ReactionKind, { label: string; icon: string }> = {
  RECOMMEND: { label: '추천해요', icon: recommendIcon },
  LIKE: { label: '좋아요', icon: likeIcon },
  MOVED: { label: '감동이에요', icon: movedIcon },
  ANGRY: { label: '화나요', icon: angryIcon },
  SAD: { label: '슬퍼요', icon: sadIcon },
}

/** 1,234 below ten thousand, then 1.2만 / 3억 (android reactionCountLabel). */
function reactionCountLabel(count: number): string {
  if (count < 10_000) return count.toLocaleString('ko-KR')
  const unit = count >= 100_000_000 ? 100_000_000 : 10_000
  const tenths = Math.floor(count / (unit / 10))
  const whole = Math.floor(tenths / 10)
  const fraction = tenths % 10
  return `${whole}${fraction ? `.${fraction}` : ''}${unit === 10_000 ? '만' : '억'}`
}

/** "이 기사를 어떻게 보셨나요?" (android ArticleReactionSection): everyone sees the counts; choosing one needs an
 * account, and choosing the selected one again clears it. */
export function ArticleReactionSection({ articleId, token, viewerId }: { articleId: string; token?: string; viewerId: string }) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const location = useLocation()
  const queryKey = ['reactions', viewerId, articleId]
  const reactions = useQuery({ queryKey, queryFn: () => api.reactions(token, articleId), staleTime: 60_000 })
  const mutation = useMutation({
    mutationFn: (kind: ReactionKind | null) => {
      if (!token) throw new Error('로그인이 필요해요.')
      return api.setReaction(token, articleId, kind)
    },
    onSuccess: (page) => {
      queryClient.setQueryData<ArticleReactions>(queryKey, page)
      void queryClient.invalidateQueries({ queryKey: ['home-highlights'] })
    },
  })
  const page = reactions.data
  const pending = mutation.isPending
  const actionKind = pending ? (mutation.variables ?? page?.my_reaction ?? null) : null
  const error = mutation.isError ? '반응을 저장하지 못했어요' : reactions.isError && !page ? '반응을 불러오지 못했어요' : null

  function choose(kind: ReactionKind) {
    if (!token) {
      navigate('/login', { state: { from: `${location.pathname}${location.search}` } })
      return
    }
    if (!page || pending) return
    mutation.mutate(page.my_reaction === kind ? null : kind)
  }

  function retry() {
    if (mutation.isError) mutation.mutate(mutation.variables ?? null)
    else void reactions.refetch()
  }

  return (
    <section aria-labelledby="article-reactions-title" className="mt-7 border-t border-[var(--line)]/65 pb-3 pt-4 md:mt-12 md:border-b" data-testid="article-reactions">
      <h2 id="article-reactions-title" className="mb-2 text-base font-semibold leading-[23px]">이 기사를 어떻게 보셨나요?</h2>
      <div className="grid grid-cols-5 gap-0.5" role="group" aria-label="기사 반응">
        {REACTION_KINDS.map((kind) => {
          const { label, icon } = REACTIONS[kind]
          const selected = page?.my_reaction === kind
          const count = page?.counts[kind]
          return (
            <button
              key={kind}
              type="button"
              aria-pressed={selected}
              aria-label={`${label}, ${count == null ? '불러오는 중' : `${count}명`}`}
              disabled={(Boolean(token) && !page) || pending}
              onClick={() => choose(kind)}
              className={cn(
                'flex min-h-[60px] flex-col items-center justify-center gap-1 rounded-[9px] px-0.5 py-2 transition-colors',
                'hover:bg-[var(--inset)] focus:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ink-diff)] disabled:cursor-default disabled:hover:bg-transparent',
                selected ? 'bg-[var(--tint-diff)]/50 text-[var(--ink-diff)] hover:bg-[var(--tint-diff)]/60' : 'text-[var(--muted)]',
              )}
            >
              <span className="flex items-center gap-[3px]">
                <span className="grid size-[21px] place-items-center">
                  {pending && actionKind === kind
                    ? <LoaderCircle className="animate-spin" size={16} aria-hidden="true" />
                    : <img src={icon} alt="" className="size-[21px]" />}
                </span>
                {count == null
                  ? <span className="h-2 w-3.5 rounded-[3px] bg-[var(--inset)]" />
                  : <span className="text-xs font-semibold tabular-nums">{reactionCountLabel(count)}</span>}
              </span>
              <span className={cn('text-[11px] leading-[15px]', selected && 'font-semibold')}>{label}</span>
            </button>
          )
        })}
      </div>
      {error && (
        <p className="mt-1.5 flex items-center justify-center gap-1 text-[11px] text-[var(--muted)]" role="status">
          {error}
          <button type="button" onClick={retry} disabled={pending || reactions.isFetching}
            className="rounded px-2 py-1 font-medium text-[var(--ink)] hover:bg-[var(--inset)]">다시 시도</button>
        </p>
      )}
    </section>
  )
}
