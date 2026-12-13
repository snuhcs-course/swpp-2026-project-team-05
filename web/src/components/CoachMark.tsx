import { useEffect, useId, useLayoutEffect, useRef, useState } from 'react'

interface Box { top: number; left: number; width: number; height: number }

const PAD = 6
const GAP = 12
const TOOLTIP_WIDTH = 360

function sameBox(a: Box | null, b: Box | null) {
  return a === b || (!!a && !!b && a.top === b.top && a.left === b.left && a.width === b.width && a.height === b.height)
}

/** The union of the elements' boxes in the viewport, or null while none is there with a size. */
function measure(selectors: string[]): Box | null {
  const rects = selectors
    .map((selector) => document.querySelector(selector)?.getBoundingClientRect())
    .filter((rect): rect is DOMRect => Boolean(rect && rect.width > 0 && rect.height > 0))
  if (!rects.length) return null
  const top = Math.min(...rects.map((r) => r.top))
  const left = Math.min(...rects.map((r) => r.left))
  const bottom = Math.max(...rects.map((r) => r.bottom))
  const right = Math.max(...rects.map((r) => r.right))
  return { top: top - PAD, left: left - PAD, width: right - left + PAD * 2, height: bottom - top + PAD * 2 }
}

/**
 * The app's coach mark (android CoachMarkOverlay + CoachTooltip) for the desktop reader: dims the page except the
 * elements matching `targets`, and puts the step's card beside them. Clicks outside the spotlight are blocked;
 * clicking the spotlight runs `onSpotlight`. Escape runs `onDismiss`.
 */
export function CoachMark({ targets, stepLabel, title, body, primaryLabel, onPrimary, secondaryLabel, onSecondary, onSpotlight, onDismiss }: {
  targets: string[]
  stepLabel: string
  title: string
  body: string
  primaryLabel: string
  onPrimary: () => void
  secondaryLabel?: string
  onSecondary?: () => void
  onSpotlight?: () => void
  onDismiss: () => void
}) {
  const titleId = useId()
  const [box, setBox] = useState<Box | null>(null)
  const primaryRef = useRef<HTMLButtonElement | null>(null)

  const key = targets.join('\n')

  // Bring the target into view once per step, then follow it while the page scrolls or resizes.
  useEffect(() => {
    const element = document.querySelector(key.split('\n')[0])
    const rect = element?.getBoundingClientRect()
    if (element && rect && (rect.top < 80 || rect.bottom > window.innerHeight - 40)) {
      element.scrollIntoView?.({ block: 'center', behavior: 'smooth' })
    }
  }, [key])

  useLayoutEffect(() => {
    let frame = 0
    const update = () => setBox((current) => {
      const next = measure(key.split('\n'))
      return sameBox(current, next) ? current : next
    })
    const tick = () => {
      update()
      frame = window.requestAnimationFrame(tick)
    }
    if (typeof window.requestAnimationFrame === 'function') tick()
    else update()
    window.addEventListener('resize', update)
    return () => {
      if (frame) window.cancelAnimationFrame(frame)
      window.removeEventListener('resize', update)
    }
  }, [key])

  useEffect(() => {
    primaryRef.current?.focus({ preventScroll: true })
  }, [key, title])

  useEffect(() => {
    const onKey = (event: KeyboardEvent) => {
      if (event.key !== 'Escape') return
      event.preventDefault()
      onDismiss()
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
  }, [onDismiss])

  const viewportWidth = typeof window === 'undefined' ? 1200 : window.innerWidth
  const viewportHeight = typeof window === 'undefined' ? 800 : window.innerHeight
  const width = Math.min(TOOLTIP_WIDTH, viewportWidth - 32)
  const below = !box || box.top + box.height / 2 < viewportHeight / 2
  const cardStyle = box
    ? {
        width,
        left: Math.min(Math.max(16, box.left), viewportWidth - width - 16),
        ...(below ? { top: box.top + box.height + GAP } : { bottom: viewportHeight - box.top + GAP }),
      }
    : { width, left: '50%', top: '50%', transform: 'translate(-50%, -50%)' }

  return (
    <div className="fixed inset-0 z-50" role="dialog" aria-modal="true" aria-labelledby={titleId} data-testid="reader-coach">
      {box ? (
        <>
          {/* Clicks anywhere but the spotlight are swallowed. */}
          <div className="absolute inset-0" onClick={(event) => event.stopPropagation()} />
          <button
            type="button"
            tabIndex={-1}
            aria-hidden="true"
            onClick={onSpotlight}
            style={{ top: box.top, left: box.left, width: box.width, height: box.height }}
            className="absolute rounded-[14px] shadow-[0_0_0_9999px_rgb(14_17_28/0.66)] outline-none"
          />
        </>
      ) : (
        <div className="absolute inset-0 bg-[rgb(14_17_28/0.66)]" />
      )}
      <div
        style={cardStyle}
        className="animate-in absolute grid gap-1.5 rounded-[18px] bg-[var(--card)] pb-3 pl-5 pr-4 pt-[18px] text-[var(--ink)] shadow-2xl"
      >
        <p className="text-xs font-bold text-[var(--ink-diff)]">{stepLabel}</p>
        <h2 id={titleId} className="text-lg font-bold leading-[25px]">{title}</h2>
        <p className="text-sm leading-[21px] text-[var(--ink2)]">{body}</p>
        <div className="mt-1.5 flex items-center">
          {secondaryLabel && onSecondary && (
            <button type="button" onClick={onSecondary} className="min-h-11 px-1 text-sm text-[var(--muted)] hover:text-[var(--ink)]">
              {secondaryLabel}
            </button>
          )}
          <button
            ref={primaryRef}
            type="button"
            onClick={onPrimary}
            className="ml-auto inline-flex h-10 items-center rounded-full bg-[var(--accent)] px-5 text-sm font-semibold text-[var(--on-accent)] hover:opacity-90"
          >
            {primaryLabel}
          </button>
        </div>
      </div>
    </div>
  )
}
