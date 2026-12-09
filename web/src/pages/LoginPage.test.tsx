import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../lib/api'
import { LoginPage } from './LoginPage'

const auth = vi.hoisted(() => ({ session: null, login: vi.fn(), register: vi.fn(), socialLogin: vi.fn() }))
vi.mock('../auth/useAuth', () => ({ useAuth: () => auth }))

const noProviders = { email_enabled: true, google_client_id: null, kakao_native_key: null }

function show() {
  return render(<MemoryRouter initialEntries={[{ pathname: '/login', state: { from: '/saved' } }]}>
    <Routes><Route path="/login" element={<LoginPage />} />
      <Route path="/saved" element={<p>Saved destination</p>} /></Routes>
  </MemoryRouter>)
}
function form() { return screen.getByLabelText('비밀번호').closest('form')! }
function loginButton() { return screen.getByRole('button', { name: '로그인' }) }
function fillLogin() {
  fireEvent.change(screen.getByLabelText('이메일 또는 사용자 이름'), { target: { value: 'reader' } })
  fireEvent.change(screen.getByLabelText('비밀번호'), { target: { value: 'private-password' } })
}
function fillRegistration() {
  fireEvent.click(screen.getByRole('button', { name: '회원가입' }))
  fireEvent.change(screen.getByLabelText('이메일'), { target: { value: 'reader@example.com' } })
  fireEvent.change(screen.getByLabelText('사용자 이름'), { target: { value: 'reader' } })
  fireEvent.change(screen.getByLabelText('비밀번호'), { target: { value: 'private-password' } })
  fireEvent.change(screen.getByLabelText('비밀번호 확인'), { target: { value: 'private-password' } })
}
function codeForm() { return screen.getByLabelText('인증번호').closest('form')! }

describe('account form retry handling', () => {
  beforeEach(() => {
    vi.restoreAllMocks(); vi.clearAllMocks(); vi.useFakeTimers()
    vi.spyOn(api, 'authOptions').mockResolvedValue(noProviders)
  })
  afterEach(() => { cleanup(); vi.useRealTimers() })

  it('preserves fields and origin, separates forms, and unlocks without replaying credentials', async () => {
    auth.login.mockRejectedValue(new ApiError('limited', 429, 'RATE_LIMITED', {}, 2))
    show(); fillLogin()
    await act(async () => { fireEvent.submit(form()); fireEvent.submit(form()) })
    expect(loginButton()).toBeDisabled()
    expect(screen.getByRole('alert')).toHaveTextContent('요청이 많아요. 잠시 후 다시 시도해 주세요.')
    fireEvent.submit(form())
    expect(auth.login).toHaveBeenCalledTimes(1)
    expect(screen.getByLabelText('비밀번호')).toHaveValue('private-password')
    fireEvent.click(screen.getByRole('button', { name: '회원가입' }))
    expect(screen.getByRole('button', { name: '이메일 인증하기' })).toBeEnabled()
    fireEvent.click(screen.getByRole('button', { name: '로그인' }))
    expect(loginButton()).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(2000) })
    expect(loginButton()).toBeEnabled()
    expect(auth.login).toHaveBeenCalledTimes(1)
    fireEvent.click(screen.getByRole('link', { name: '로그인 없이 둘러보기' }))
    expect(screen.getByText('Saved destination')).toBeInTheDocument()
  })

  it('recovers from unavailable services without clearing fields or retrying', async () => {
    auth.login.mockRejectedValue(new ApiError('지금은 로그인 요청을 처리할 수 없어요.', 503, 'AUTH_UNAVAILABLE'))
    show(); fillLogin()
    await act(async () => { fireEvent.submit(form()) })
    expect(loginButton()).toBeEnabled()
    expect(screen.getByRole('alert')).toHaveTextContent('지금은 로그인 요청을 처리할 수 없어요.')
    expect(screen.getByLabelText('이메일 또는 사용자 이름')).toHaveValue('reader')
    expect(auth.login).toHaveBeenCalledTimes(1)
  })

  it('does not replay a registration whose response was lost', async () => {
    vi.spyOn(api, 'startEmail').mockResolvedValue({ challenge_id: 'signup-proof', expires_at: '2099-11-30T00:00:00Z', retry_after: 60 })
    auth.register.mockRejectedValue(new TypeError('network'))
    show(); fillRegistration()
    await act(async () => { fireEvent.submit(form()) })
    expect(auth.register).not.toHaveBeenCalled()
    expect(screen.getByText('인증번호는 10분 동안 사용할 수 있어요.')).toBeInTheDocument()
    fireEvent.change(screen.getByLabelText('인증번호'), { target: { value: '246801' } })
    await act(async () => { fireEvent.submit(codeForm()) })
    await act(async () => { vi.advanceTimersByTime(60_000) })
    expect(auth.register).toHaveBeenCalledTimes(1)
    expect(screen.getByText('reader@example.com')).toBeInTheDocument()
    expect(screen.getByLabelText('인증번호')).toHaveValue('246801')
    expect(auth.register).toHaveBeenCalledWith('reader@example.com', 'reader', 'private-password',
      { challenge_id: 'signup-proof', verification_code: '246801' })
    expect(screen.getByRole('alert')).toHaveTextContent('요청을 처리하지 못했어요. 다시 시도해 주세요.')
    expect(screen.getByRole('button', { name: '인증하고 가입하기' })).toBeEnabled()
  })

  it('resends only on request, replaces the proof and preserves the destination', async () => {
    const start = vi.spyOn(api, 'startEmail')
      .mockResolvedValueOnce({ challenge_id: 'first', expires_at: '2099-11-30T00:00:00Z', retry_after: 2 })
      .mockResolvedValueOnce({ challenge_id: 'second', expires_at: '2099-11-30T00:00:00Z', retry_after: 2 })
    auth.register.mockResolvedValue(undefined)
    show(); fillRegistration()
    await act(async () => { fireEvent.submit(form()) })
    expect(screen.getByRole('button', { name: '2초 후 다시 보내기' })).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(2000) })
    expect(start).toHaveBeenCalledTimes(1)
    await act(async () => { fireEvent.click(screen.getByRole('button', { name: '인증번호 다시 보내기' })) })
    fireEvent.change(screen.getByLabelText('인증번호'), { target: { value: '135790' } })
    await act(async () => { fireEvent.submit(codeForm()) })
    expect(auth.register).toHaveBeenCalledWith('reader@example.com', 'reader', 'private-password',
      { challenge_id: 'second', verification_code: '135790' })
    expect(screen.getByText('Saved destination')).toBeInTheDocument()
  })
})

describe('Google sign-in', () => {
  const initialize = vi.fn()
  const renderButton = vi.fn()
  beforeEach(() => {
    vi.restoreAllMocks(); vi.clearAllMocks()
    window.google = { accounts: { id: { initialize, renderButton } } }
  })
  afterEach(() => { cleanup(); delete window.google })

  it('binds the ID token to the server nonce and signs in with the challenge', async () => {
    vi.spyOn(api, 'authOptions').mockResolvedValue({ ...noProviders, google_client_id: 'web-client' })
    vi.spyOn(api, 'socialChallenge').mockResolvedValue({ challenge_id: 'challenge-1', nonce: 'nonce-1', client_id: 'web-client' })
    auth.socialLogin.mockResolvedValue(undefined)
    show()
    await waitFor(() => expect(renderButton).toHaveBeenCalled())
    expect(screen.getByText('또는 이메일로 로그인')).toBeInTheDocument()
    const config = initialize.mock.calls.at(-1)![0]
    expect(config).toMatchObject({ client_id: 'web-client', nonce: 'nonce-1' })
    await act(async () => { config.callback({ credential: 'google-id-token' }) })
    expect(auth.socialLogin).toHaveBeenCalledWith('challenge-1', 'google-id-token')
    expect(screen.getByText('Saved destination')).toBeInTheDocument()
  })
})
