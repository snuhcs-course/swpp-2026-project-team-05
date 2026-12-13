import { useEffect } from 'react'
import { getPreferences, usePreferences, type ThemePreference } from './preferences'

const DARK_QUERY = '(prefers-color-scheme: dark)'

function systemPrefersDark() {
  return typeof window.matchMedia === 'function' && window.matchMedia(DARK_QUERY).matches
}

/** 화면 설정 → `data-theme` on <html>: 기기 설정 follows the browser, 라이트/다크 are fixed. */
export function applyTheme(preference: ThemePreference = getPreferences().theme) {
  const dark = preference === 'dark' || (preference === 'system' && systemPrefersDark())
  const root = document.documentElement
  root.dataset.theme = dark ? 'dark' : 'light'
  document.querySelector('meta[name="theme-color"]')?.setAttribute('content', dark ? '#202124' : '#ffffff')
}

/** Keeps the page theme in step with the preference and, for 기기 설정, with the browser's live setting. */
export function useThemeSync() {
  const { theme } = usePreferences()
  useEffect(() => {
    applyTheme(theme)
    if (theme !== 'system' || typeof window.matchMedia !== 'function') return
    const media = window.matchMedia(DARK_QUERY)
    const onChange = () => applyTheme('system')
    media.addEventListener('change', onChange)
    return () => media.removeEventListener('change', onChange)
  }, [theme])
}

export function ThemeSync() {
  useThemeSync()
  return null
}
