import { useState } from 'react'
import type { Publisher } from '../lib/types'
import { cn } from '../lib/utils'

/** The publisher's bundled logo (public/publishers, the same files as the Android app); its initial when there is none. */
export function PublisherLogo({ publisher, size = 24, className }: {
  publisher: Pick<Publisher, 'code' | 'name'>
  size?: number
  className?: string
}) {
  const [failed, setFailed] = useState(!/^[a-z0-9_-]+$/.test(publisher.code))
  return (
    <span
      aria-hidden="true"
      style={{ width: size, height: size }}
      className={cn('inline-grid shrink-0 place-items-center overflow-hidden rounded-[6px] border border-[var(--line)]', failed ? 'bg-[var(--inset)]' : 'bg-[#fff]', className)}
    >
      {failed
        ? <span className="text-[10px] font-bold text-[var(--muted)]">{publisher.name.slice(0, 1)}</span>
        : <img src={`/publishers/${publisher.code}.png`} alt="" className="size-full object-contain p-[2px]" onError={() => setFailed(true)} />}
    </span>
  )
}
