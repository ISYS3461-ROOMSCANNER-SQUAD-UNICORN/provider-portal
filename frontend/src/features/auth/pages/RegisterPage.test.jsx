import { act, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { registerAccount, resendActivation } from '../api/authApi.js'
import RegisterPage from './RegisterPage.jsx'

vi.mock('../api/authApi.js', () => ({
  registerAccount: vi.fn(),
  activateAccount: vi.fn(),
  resendActivation: vi.fn(),
}))

function fillRegistration({ password = 'Harbor12!' } = {}) {
  fireEvent.change(screen.getByLabelText(/Email/), { target: { value: 'frontdesk@example.com' } })
  fireEvent.change(screen.getByLabelText(/Phone/), { target: { value: '6502530000' } })
  fireEvent.change(screen.getByLabelText(/Country of residence/), { target: { value: 'US' } })
  fireEvent.change(screen.getByLabelText(/Company name/), { target: { value: 'Harbor Mist Hotel' } })
  fireEvent.change(screen.getByLabelText(/Address/), { target: { value: '221 W 44th St' } })
  fireEvent.change(screen.getByLabelText('Password *'), { target: { value: password } })
  fireEvent.change(screen.getByLabelText(/Repeat password/), { target: { value: password } })
}

describe('registration screen', () => {
  beforeEach(() => vi.clearAllMocks())

  it('submits the mock fields and shows the sent-email state', async () => {
    registerAccount.mockResolvedValue(null)
    render(<MemoryRouter><RegisterPage /></MemoryRouter>)
    fillRegistration()
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('heading', { name: 'Check your email' })).toBeInTheDocument()
    expect(registerAccount).toHaveBeenCalledWith(expect.objectContaining({
      email: 'frontdesk@example.com',
      phone: '+16502530000',
      countryOfResidence: 'US',
      password: 'Harbor12!',
      repeatPassword: 'Harbor12!',
    }))
  })

  it.each(['resolve', 'reject'])('keeps the new form when a pending resend settles (%s)', async outcome => {
    const pending = Promise.withResolvers()
    resendActivation.mockReturnValue(pending.promise)
    registerAccount.mockResolvedValue(null)
    render(<MemoryRouter><RegisterPage /></MemoryRouter>)
    fillRegistration()
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByRole('heading', { name: 'Check your email' })).toBeInTheDocument()
    fireEvent.click(screen.getByRole('button', { name: 'Resend link' }))
    fireEvent.click(screen.getByRole('button', { name: 'Use another email' }))

    await act(async () => pending[outcome](new Error('Delivery failed')))
    expect(screen.getByRole('heading', { name: 'Create your provider account' })).toBeInTheDocument()
    expect(screen.getByLabelText(/Email/)).toHaveValue('')
  })

  it('marks the password field and prevents an invalid submission', () => {
    render(<MemoryRouter><RegisterPage /></MemoryRouter>)
    fillRegistration({ password: 'password1' })
    fireEvent.click(screen.getByRole('button', { name: 'Create account' }))

    expect(screen.getByText(/uppercase letter, a number and a special character/)).toBeInTheDocument()
    expect(registerAccount).not.toHaveBeenCalled()
  })
})
