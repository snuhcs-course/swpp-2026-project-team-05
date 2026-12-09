import { Fragment, type ReactNode, useEffect, useState } from 'react'

export const HEADLINE_DWELL_MS = 5_000
export const HEADLINE_INITIAL_DELAY_MS = 3_000
export const ISSUE_INITIAL_DELAY_MS = 5_500

function motionQuery() {
  return typeof window !== 'undefined' && typeof window.matchMedia === 'function'
    ? window.matchMedia('(prefers-reduced-motion: reduce)') : null
}

function useReducedMotion() {
  const [reduced, setReduced] = useState(() => motionQuery()?.matches ?? false)
  useEffect(() => {
    const query = motionQuery()
    if (!query) return
    const onChange = () => setReduced(query.matches)
    query.addEventListener?.('change', onChange)
    return () => query.removeEventListener?.('change', onChange)
  }, [])
  return reduced
}

/** `rows` of `items` starting at `start`, wrapping, each with its 1-based position (android headlineWindow). */
function headlineWindow<T>(items: T[], start: number, rows: number) {
  return Array.from({ length: Math.min(rows, items.length) }, (_, offset) => {
    const index = (Math.max(0, start) + offset) % items.length
    return { position: index + 1, item: items[index] }
  })
}

/**
 * The app's rolling headline window (android RotatingHeadlines): shows `rows` items and steps to the next one every
 * five seconds when there are more. It holds still while hovered or focused, while the tab is hidden, and under
 * prefers-reduced-motion.
 */
export function RotatingHeadlines<T>({ items, rows, initialDelay = HEADLINE_INITIAL_DELAY_MS, className, label, children }: {
  items: T[]
  rows: number
  initialDelay?: number
  className?: string
  label: string
  children: (item: T, position: number) => ReactNode
}) {
  const reduced = useReducedMotion()
  const [start, setStart] = useState(0)
  const [held, setHeld] = useState(false)
  const [hidden, setHidden] = useState(() => typeof document !== 'undefined' && document.visibilityState === 'hidden')
  const rolling = !reduced && !held && !hidden && items.length > rows

  useEffect(() => {
    const onVisibility = () => setHidden(document.visibilityState === 'hidden')
    document.addEventListener('visibilitychange', onVisibility)
    return () => document.removeEventListener('visibilitychange', onVisibility)
  }, [])

  useEffect(() => {
    if (!rolling) return
    let timer = window.setTimeout(function step() {
      setStart((current) => (current + 1) % items.length)
      timer = window.setTimeout(step, HEADLINE_DWELL_MS)
    }, initialDelay)
    return () => window.clearTimeout(timer)
  }, [rolling, items.length, initialDelay])

  const shown = headlineWindow(items, start % Math.max(1, items.length), rows)
  return (
    <div
      className={className}
      aria-label={label}
      data-rolling={rolling || undefined}
      onMouseEnter={() => setHeld(true)}
      onMouseLeave={() => setHeld(false)}
      onFocus={() => setHeld(true)}
      onBlur={(event) => { if (!event.currentTarget.contains(event.relatedTarget as Node | null)) setHeld(false) }}
    >
      <div key={start} className={reduced ? undefined : 'animate-in'}>
        {shown.map(({ item, position }) => <Fragment key={position}>{children(item, position)}</Fragment>)}
      </div>
    </div>
  )
}
