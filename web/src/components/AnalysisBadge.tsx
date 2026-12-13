import type { AnalysisState } from '../lib/types'
import { cn } from '../lib/utils'

const labels: Record<AnalysisState, string> = {
  READY: '분석 완료',
  PARTIAL: '일부 분석',
  PROCESSING: '분석 중',
  NOT_STARTED: '분석 대기',
  FAILED: '분석 없음',
}

export function AnalysisBadge({ state }: { state: AnalysisState }) {
  return (
    <span className={cn(
      'inline-flex items-center gap-1.5 text-xs font-medium',
      state === 'READY' ? 'text-[var(--ink-diff)]' : 'text-[var(--muted)]',
    )}>
      <span className={cn('size-1.5 rounded-full bg-[var(--line)]', state === 'READY' && 'bg-[var(--ink-diff)]')} />
      {labels[state]}
    </span>
  )
}
