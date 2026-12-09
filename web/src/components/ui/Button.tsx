import { cva, type VariantProps } from 'class-variance-authority'
import type { ButtonHTMLAttributes } from 'react'
import { cn } from '../../lib/utils'

const buttonVariants = cva(
  'inline-flex items-center justify-center gap-2 border text-sm font-semibold transition-colors focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-[var(--ink)] focus-visible:ring-offset-2 focus-visible:ring-offset-[var(--bg)] disabled:pointer-events-none disabled:opacity-50',
  {
    variants: {
      variant: {
        primary: 'border-[var(--accent)] bg-[var(--accent)] text-[var(--on-accent)] hover:opacity-90',
        outline: 'border-[var(--line)] bg-transparent text-[var(--ink)] hover:border-[var(--ink)] hover:bg-[var(--card)]',
        ghost: 'border-transparent bg-transparent text-[var(--ink2)] hover:text-[var(--ink)]',
      },
      size: {
        default: 'h-11 px-5',
        small: 'h-9 px-3',
        icon: 'size-10',
      },
    },
    defaultVariants: { variant: 'primary', size: 'default' },
  },
)

interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement>, VariantProps<typeof buttonVariants> {}

export function Button({ className, variant, size, ...props }: ButtonProps) {
  return <button className={cn(buttonVariants({ variant, size }), className)} {...props} />
}
