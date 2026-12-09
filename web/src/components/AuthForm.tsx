import { LoaderCircle } from 'lucide-react'
import { useId, useState, type InputHTMLAttributes, type ReactNode } from 'react'
import { cn } from '../lib/utils'

/** The app's BrandRow: the mark and the serif wordmark. */
export function BrandRow({ compact = false }: { compact?: boolean }) {
  return (
    <span className="inline-flex items-center gap-[9px]">
      <img src="/favicon.svg" alt="" className={compact ? 'size-[23px]' : 'size-[27px]'} />
      <span className={cn('font-serif font-bold tracking-[-0.02em] text-[var(--ink)]', compact ? 'text-lg' : 'text-xl')}>
        FrameLESS
      </span>
    </span>
  )
}

type FieldProps = Omit<InputHTMLAttributes<HTMLInputElement>, 'id'> & {
  label: string
  error?: string
  trailing?: ReactNode
}

const fieldClass = 'h-[52px] w-full rounded-[13px] border bg-[var(--card)] px-4 text-[15px] text-[var(--ink)] outline-none transition-colors placeholder:text-[var(--muted)] focus:border-[var(--accent)] disabled:opacity-60'

/** The app's OutlinedTextField with authFieldColors: a 13px-rounded field on the card colour. */
export function AuthField({ label, error, trailing, className, ...props }: FieldProps) {
  const id = useId()
  return (
    <div className="grid gap-1.5">
      <label htmlFor={id} className="text-[13px] font-medium text-[var(--ink2)]">{label}</label>
      <div className="relative">
        <input
          id={id}
          aria-invalid={error ? true : undefined}
          className={cn(fieldClass, error ? 'border-[var(--danger)]' : 'border-[var(--line)]', trailing ? 'pr-16' : '', className)}
          {...props}
        />
        {trailing && <div className="absolute inset-y-0 right-1.5 flex items-center">{trailing}</div>}
      </div>
      {error && <p className="text-xs leading-[18px] text-[var(--danger)]">{error}</p>}
    </div>
  )
}

/** PasswordField: 보기 / 숨김 toggles the text, announced as 비밀번호 보기 / 비밀번호 숨기기. */
export function PasswordField(props: Omit<FieldProps, 'type' | 'trailing'>) {
  const [visible, setVisible] = useState(false)
  return (
    <AuthField
      {...props}
      type={visible ? 'text' : 'password'}
      trailing={(
        <button
          type="button"
          disabled={props.disabled}
          aria-label={visible ? '비밀번호 숨기기' : '비밀번호 보기'}
          onClick={() => setVisible((current) => !current)}
          className="h-9 rounded-lg px-2.5 text-xs font-medium text-[var(--accent)] hover:bg-[var(--inset)]"
        >{visible ? '숨김' : '보기'}</button>
      )}
    />
  )
}

/** AuthPrimaryButton: full width, 52px, accent; the inset colour while disabled. */
export function AuthPrimaryButton({ label, loading, disabled }: { label: string; loading: boolean; disabled?: boolean }) {
  return (
    <button
      type="submit"
      disabled={loading || disabled}
      className="flex h-[52px] w-full items-center justify-center gap-2.5 rounded-[13px] bg-[var(--accent)] text-sm font-semibold text-[var(--on-accent)] transition-opacity hover:opacity-90 disabled:bg-[var(--inset)] disabled:text-[var(--muted)] disabled:hover:opacity-100"
    >
      {loading && <LoaderCircle className="animate-spin" size={16} aria-hidden />}
      {label}
    </button>
  )
}

export function AuthDivider({ label }: { label: string }) {
  return (
    <div className="flex items-center gap-3.5 py-[22px]">
      <hr className="flex-1 border-[var(--line)]" />
      <span className="text-[11px] text-[var(--muted)]">{label}</span>
      <hr className="flex-1 border-[var(--line)]" />
    </div>
  )
}

/** OwnershipMessages: one live line, the error in the danger colour or the notice in ink2. */
export function AuthMessage({ error, notice }: { error?: string; notice?: string }) {
  if (error) return <p role="alert" className="mt-3 text-[13px] leading-5 text-[var(--danger)]">{error}</p>
  if (notice) return <p role="status" className="mt-3 text-[13px] leading-5 text-[var(--ink2)]">{notice}</p>
  return null
}
