import { useEffect, useRef } from 'react'
import { api } from '../lib/api'

export const QUALIFIED_READ_MS = 3_000

/**
 * Records one view of an open article for 실시간 트렌드, the way the app's QualifiedReadTracker does: after three
 * seconds with the page in front, at most once per visit. Hiding the tab restarts the wait; signing in or out during
 * the visit restarts it for the new identity without recording twice. Best effort: a failure is ignored.
 */
export function useQualifiedRead(articleId: string | undefined, token: string | undefined) {
  const visit = useRef<{ articleId: string; attempted: boolean } | null>(null)

  useEffect(() => {
    if (!articleId) return
    if (visit.current?.articleId !== articleId) visit.current = { articleId, attempted: false }
    const current = visit.current
    if (current.attempted) return
    let timer: number | undefined
    const stop = () => {
      if (timer !== undefined) window.clearTimeout(timer)
      timer = undefined
    }
    const arm = () => {
      stop()
      if (current.attempted || document.visibilityState === 'hidden') return
      timer = window.setTimeout(() => {
        current.attempted = true
        try {
          api.recordView(token, articleId)?.catch(() => undefined)
        } catch {
          // Analytics never interrupts reading.
        }
      }, QUALIFIED_READ_MS)
    }
    const onVisibility = () => (document.visibilityState === 'hidden' ? stop() : arm())
    arm()
    document.addEventListener('visibilitychange', onVisibility)
    return () => {
      stop()
      document.removeEventListener('visibilitychange', onVisibility)
    }
  }, [articleId, token])
}
