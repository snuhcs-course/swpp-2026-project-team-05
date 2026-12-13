import { LoaderCircle, X } from 'lucide-react'
import { useEffect, useState } from 'react'
import type { Publisher } from '../lib/types'
import { PublisherLogo } from './PublisherLogo'

export function ManageSourcesDialog({
  open,
  publishers,
  isSaving,
  errorMessage,
  onClose,
  onSave,
}: {
  open: boolean
  publishers: Publisher[]
  isSaving: boolean
  errorMessage?: string
  onClose: () => void
  onSave: (codes: string[]) => void
}) {
  const [draft, setDraft] = useState<string[]>(() => (
    publishers.filter((publisher) => publisher.is_followed).map((publisher) => publisher.code)
  ))

  useEffect(() => {
    if (!open) return
    function closeOnEscape(event: KeyboardEvent) {
      if (event.key === 'Escape' && !isSaving) onClose()
    }
    window.addEventListener('keydown', closeOnEscape)
    return () => window.removeEventListener('keydown', closeOnEscape)
  }, [isSaving, onClose, open])

  function toggle(code: string) {
    setDraft((current) => current.includes(code)
      ? current.filter((item) => item !== code)
      : [...current, code])
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-[#000]/40 p-6" onMouseDown={(event) => {
      if (event.target === event.currentTarget && !isSaving) onClose()
    }}>
      <section
        role="dialog"
        aria-modal="true"
        aria-labelledby="manage-sources-title"
        className="flex max-h-[80vh] w-full max-w-md flex-col rounded-2xl bg-[var(--card)] p-6 shadow-2xl"
      >
        <div className="flex items-center gap-3">
          <h2 id="manage-sources-title" className="flex-1 text-lg font-bold">언론사 관리</h2>
          <button type="button" aria-label="닫기" className="grid size-9 place-items-center rounded-full text-[var(--muted)] hover:bg-[var(--inset)]" disabled={isSaving} onClick={onClose}>
            <X size={18} />
          </button>
        </div>
        <p className="mt-1 text-xs leading-5 text-[var(--muted)]">
          선택한 언론사는 구독 피드에만 반영되며 기사 분석에는 영향을 주지 않아요.
        </p>

        <div className="mt-4 -mx-2 overflow-y-auto">
          {publishers.map((publisher) => (
            <label key={publisher.code} className="flex cursor-pointer items-center gap-3 rounded-lg px-2 py-2.5 text-[15px] hover:bg-[var(--inset)]">
              <PublisherLogo publisher={publisher} size={28} />
              <span className="flex-1">{publisher.name}</span>
              <input
                type="checkbox"
                className="size-[18px] accent-[var(--accent)]"
                checked={draft.includes(publisher.code)}
                disabled={isSaving}
                onChange={() => toggle(publisher.code)}
              />
            </label>
          ))}
        </div>

        {errorMessage && <p role="alert" className="mt-3 text-[13px] text-[var(--danger)]">{errorMessage}</p>}
        <div className="mt-5 flex justify-end gap-2">
          <button type="button" disabled={isSaving} onClick={onClose}
            className="h-10 rounded-xl px-4 text-sm font-medium text-[var(--muted)] hover:bg-[var(--inset)]">취소</button>
          <button type="button" disabled={isSaving} onClick={() => onSave(draft)}
            className="inline-flex h-10 items-center gap-2 rounded-xl bg-[var(--accent)] px-5 text-sm font-semibold text-[var(--on-accent)] disabled:opacity-60">
            {isSaving && <LoaderCircle className="animate-spin" size={15} />}
            저장
          </button>
        </div>
      </section>
    </div>
  )
}
