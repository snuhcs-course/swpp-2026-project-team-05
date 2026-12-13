import { useSyncExternalStore } from 'react'

/** Browser-local reader preferences, mirroring the app's device settings (MY 탭) and tutorial flags. */
export type ThemePreference = 'system' | 'light' | 'dark'

export interface Preferences {
  /** 화면 설정: 기기 설정 / 라이트 / 다크 */
  theme: ThemePreference
  /** 기본 분석 표시: open articles with highlights shown */
  analysisDefault: boolean
  /** The reader's first-article coach (and the 뉴스 탭 reading-guide card) has been seen. */
  readerCoachSeen: boolean
  /** The first-visit onboarding has been seen. */
  onboardingSeen: boolean
}

const KEY = 'frameless.preferences'
const EVENT = 'frameless:preferences'
const DEFAULTS: Preferences = { theme: 'system', analysisDefault: true, readerCoachSeen: false, onboardingSeen: false }

let cached: Preferences | null = null

function read(): Preferences {
  if (cached) return cached
  try {
    const stored = JSON.parse(window.localStorage.getItem(KEY) ?? '{}') as Partial<Preferences>
    cached = {
      theme: stored.theme === 'light' || stored.theme === 'dark' ? stored.theme : 'system',
      analysisDefault: stored.analysisDefault !== false,
      readerCoachSeen: stored.readerCoachSeen === true,
      onboardingSeen: stored.onboardingSeen === true,
    }
  } catch {
    cached = { ...DEFAULTS }
  }
  return cached
}

export function getPreferences(): Preferences {
  return read()
}

export function setPreferences(patch: Partial<Preferences>) {
  cached = { ...read(), ...patch }
  try {
    window.localStorage.setItem(KEY, JSON.stringify(cached))
  } catch {
    // Private mode or full storage: keep the in-memory value for this visit.
  }
  window.dispatchEvent(new Event(EVENT))
}

/** 튜토리얼 다시 보기: show the onboarding, the reading-guide card and the reader coach again. */
export function resetTutorials() {
  setPreferences({ readerCoachSeen: false, onboardingSeen: false })
}

function subscribe(onChange: () => void) {
  const onStorage = (event: StorageEvent) => {
    if (event.key !== KEY) return
    cached = null
    onChange()
  }
  window.addEventListener(EVENT, onChange)
  window.addEventListener('storage', onStorage)
  return () => {
    window.removeEventListener(EVENT, onChange)
    window.removeEventListener('storage', onStorage)
  }
}

export function usePreferences(): Preferences {
  return useSyncExternalStore(subscribe, read, () => DEFAULTS)
}

/** Test helper: forget the cached value so the next read comes from storage. */
export function resetPreferencesCache() {
  cached = null
}
