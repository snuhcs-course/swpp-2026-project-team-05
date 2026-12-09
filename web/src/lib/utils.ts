import { clsx, type ClassValue } from 'clsx'
import { twMerge } from 'tailwind-merge'

export function cn(...inputs: ClassValue[]) {
  return twMerge(clsx(inputs))
}

export function formatDate(value: string, withTime = false) {
  return new Intl.DateTimeFormat('ko-KR', {
    year: 'numeric',
    month: 'long',
    day: 'numeric',
    ...(withTime ? { hour: '2-digit', minute: '2-digit' } : {}),
  }).format(new Date(value))
}

export function categoryLabel(category: string) {
  if (category === 'ECONOMY') return '경제'
  return category === 'SOCIETY' ? '사회' : '정치'
}

export function categoryFromParam(value: string | null) {
  return value === 'SOCIETY' || value === 'ECONOMY' ? value : 'POLITICS'
}

/** How a view sees the event: its evaluation, or the move it reports when it evaluates nothing (the app's labels). */
export function economicStanceLabel(stance: string, direction: string | null = null) {
  if (stance === 'OBSERVED') {
    const moves: Record<string, string> = { UP: '상승', DOWN: '하락', SWING: '등락' }
    return (direction && moves[direction]) ?? '중립'
  }
  const labels: Record<string, string> = { CONCERN: '우려', OPTIMISM: '기대', LIMITED: '제한적' }
  return labels[stance] ?? stance
}

/** The A–G rubric labels, as the Android reader names them. */
export function findingCategoryLabel(category: string) {
  const labels: Record<string, string> = {
    A: '보도 태도가 드러나는 표현',
    B: '발언을 규정하는 표현',
    C: '행위를 규정하는 표현',
    D: '정도를 강조하는 표현',
    E: '평가·감정이 담긴 표현',
    F: '한쪽의 명명이 반영된 표현',
    G: '확신·범주화가 드러나는 표현',
  }
  return labels[category] ?? '표현 차이'
}
