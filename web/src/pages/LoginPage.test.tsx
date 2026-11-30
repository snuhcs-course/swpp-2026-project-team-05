import { act, cleanup, fireEvent, render, screen, within } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router-dom'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, ApiError } from '../lib/api'
import { LoginPage } from './LoginPage'

const auth = vi.hoisted(() => ({ session: null, login: vi.fn(), register: vi.fn() }))
vi.mock('../auth/useAuth', () => ({ useAuth: () => auth }))

function show() {
  return render(<MemoryRouter initialEntries={[{ pathname: '/login', state: { from: '/saved' } }]}>
    <Routes><Route path="/login" element={<LoginPage />} />
      <Route path="/saved" element={<p>Saved destination</p>} /></Routes>
  </MemoryRouter>)
}
function form() { return screen.getByLabelText('Password').closest('form')! }
function fillLogin() {
  fireEvent.change(screen.getByLabelText('Email or username'), { target: { value: 'reader' } })
  fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'private-password' } })
}

describe('account form retry handling', () => {
  beforeEach(() => { vi.restoreAllMocks(); vi.clearAllMocks(); vi.useFakeTimers() })
  afterEach(() => { cleanup(); vi.useRealTimers() })

  it('preserves fields and origin, separates forms, and unlocks without replaying credentials', async () => {
    auth.login.mockRejectedValue(new ApiError('limited', 429, 'RATE_LIMITED', {}, 2))
    show(); fillLogin()
    await act(async () => { fireEvent.submit(form()); fireEvent.submit(form()) })
    expect(within(form()).getByRole('button')).toBeDisabled()
    fireEvent.submit(form())
    expect(auth.login).toHaveBeenCalledTimes(1)
    expect(screen.getByLabelText('Password')).toHaveValue('private-password')
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))
    expect(within(form()).getByRole('button')).toBeEnabled()
    fireEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(within(form()).getByRole('button')).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(2000) })
    expect(within(form()).getByRole('button')).toBeEnabled()
    expect(auth.login).toHaveBeenCalledTimes(1)
    fireEvent.click(screen.getByRole('link', { name: 'Continue without signing in' }))
    expect(screen.getByText('Saved destination')).toBeInTheDocument()
  })

  it('recovers from unavailable services without clearing fields or retrying', async () => {
    auth.login.mockRejectedValue(new ApiError('Try again later.', 503, 'AUTH_UNAVAILABLE'))
    show(); fillLogin()
    await act(async () => { fireEvent.submit(form()) })
    expect(within(form()).getByRole('button')).toBeEnabled()
    expect(screen.getByRole('alert')).toHaveTextContent('Try again later.')
    expect(screen.getByLabelText('Email or username')).toHaveValue('reader')
    expect(auth.login).toHaveBeenCalledTimes(1)
  })

  it('does not replay a registration whose response was lost', async () => {
    vi.spyOn(api, 'startEmail').mockResolvedValue({ challenge_id: 'signup-proof', expires_at: '2099-11-30T00:00:00Z', retry_after: 60 })
    auth.register.mockRejectedValue(new TypeError('network'))
    show()
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'reader@example.com' } })
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'reader' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'private-password' } })
    await act(async () => { fireEvent.submit(form()) })
    expect(auth.register).not.toHaveBeenCalled()
    fireEvent.change(screen.getByLabelText('Verification code'), { target: { value: '246801' } })
    await act(async () => { fireEvent.submit(screen.getByLabelText('Verification code').closest('form')!) })
    await act(async () => { vi.advanceTimersByTime(60_000) })
    expect(auth.register).toHaveBeenCalledTimes(1)
    expect(screen.getByText('reader@example.com')).toBeInTheDocument()
    expect(screen.getByLabelText('Verification code')).toHaveValue('246801')
    expect(auth.register).toHaveBeenCalledWith('reader@example.com', 'reader', 'private-password',
      { challenge_id: 'signup-proof', verification_code: '246801' })
    expect(screen.getByRole('button', { name: /Verify and create account/ })).toBeEnabled()
  })

  it('resends only on request, replaces the proof and preserves the destination', async () => {
    const start = vi.spyOn(api, 'startEmail')
      .mockResolvedValueOnce({ challenge_id: 'first', expires_at: '2099-11-30T00:00:00Z', retry_after: 2 })
      .mockResolvedValueOnce({ challenge_id: 'second', expires_at: '2099-11-30T00:00:00Z', retry_after: 2 })
    auth.register.mockResolvedValue(undefined)
    show(); fireEvent.click(screen.getByRole('button', { name: 'Create account' }))
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'reader@example.com' } })
    fireEvent.change(screen.getByLabelText('Username'), { target: { value: 'reader' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'private-password' } })
    await act(async () => { fireEvent.submit(form()) })
    expect(screen.getByRole('button', { name: 'Resend in 2s' })).toBeDisabled()
    await act(async () => { vi.advanceTimersByTime(2000) })
    expect(start).toHaveBeenCalledTimes(1)
    await act(async () => { fireEvent.click(screen.getByRole('button', { name: 'Resend code' })) })
    fireEvent.change(screen.getByLabelText('Verification code'), { target: { value: '135790' } })
    await act(async () => { fireEvent.submit(screen.getByLabelText('Verification code').closest('form')!) })
    expect(auth.register).toHaveBeenCalledWith('reader@example.com', 'reader', 'private-password',
      { challenge_id: 'second', verification_code: '135790' })
    expect(screen.getByText('Saved destination')).toBeInTheDocument()
  })
})
