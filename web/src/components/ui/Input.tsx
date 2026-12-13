import type { InputHTMLAttributes } from 'react'
import { cn } from '../../lib/utils'

export function Input({ className, ...props }: InputHTMLAttributes<HTMLInputElement>) {
  return (
    <input
      className={cn(
        'h-12 w-full border border-[var(--line)] bg-[var(--card)] px-4 text-[15px] text-[var(--ink)] outline-none transition-colors placeholder:text-[var(--muted)] focus:border-[var(--ink)] focus:ring-1 focus:ring-[var(--ink)]',
        className,
      )}
      {...props}
    />
  )
}
