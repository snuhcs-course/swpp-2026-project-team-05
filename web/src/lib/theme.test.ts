import { describe, expect, it, vi } from 'vitest'
import { applyTheme } from './theme'

describe('applyTheme', () => {
  it('sets data-theme from the preference and follows the browser for 기기 설정', () => {
    applyTheme('dark')
    expect(document.documentElement.dataset.theme).toBe('dark')
    applyTheme('light')
    expect(document.documentElement.dataset.theme).toBe('light')
    vi.stubGlobal('matchMedia', (query: string) => ({ matches: query.includes('dark') }))
    applyTheme('system')
    expect(document.documentElement.dataset.theme).toBe('dark')
    vi.unstubAllGlobals()
  })
})
