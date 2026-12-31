import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { HttpError } from '../../../shared/api/client.js'
import { login, resendActivation } from '../api/authApi.js'
import LoginPage from './LoginPage.jsx'

vi.mock('../api/authApi.js', () => ({
  login: vi.fn(),
  resendActivation: vi.fn(),
}))

describe('login screen', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows the shared wrong-credentials message', async () => {
    login.mockRejectedValue(new HttpError(401, 'Wrong', 'AUTHENTICATION_FAILED'))
    render(<MemoryRouter><LoginPage /></MemoryRouter>)

    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Wrong12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByText('Email, phone or password is wrong')).toBeInTheDocument()
  })

  it('says when the account is locked', async () => {
    login.mockRejectedValue(new HttpError(401, 'Locked', 'ACCOUNT_LOCKED'))
    render(<MemoryRouter><LoginPage /></MemoryRouter>)

    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByText('Too many attempts. Try again in 15 minutes.')).toBeInTheDocument()
  })

  it('submits email and password through the auth API', async () => {
    login.mockResolvedValue({ accessToken: 'token', expiresIn: 900 })
    render(<MemoryRouter initialEntries={['/login']}><LoginPage /></MemoryRouter>)

    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Harbor12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    await vi.waitFor(() => expect(login).toHaveBeenCalledWith('frontdesk@example.com', 'Harbor12!'))
  })

  it('sends a new activation link when the account is not active yet', async () => {
    login.mockRejectedValue(new HttpError(401, 'Activate your account first.', 'ACTIVATION_REQUIRED'))
    resendActivation.mockResolvedValue(null)
    render(<MemoryRouter><LoginPage /></MemoryRouter>)

    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Harbor12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))
    fireEvent.click(await screen.findByRole('button', { name: 'Resend activation link' }))

    expect(await screen.findByText('Check your inbox for your most recent activation email.')).toBeInTheDocument()
    expect(resendActivation).toHaveBeenCalledWith({ email: 'frontdesk@example.com' })
  })

  it('does not blame the password when the server is down', async () => {
    login.mockRejectedValue(new TypeError('Failed to fetch'))
    render(<MemoryRouter><LoginPage /></MemoryRouter>)

    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByText(/Something went wrong on our side/)).toBeInTheDocument()
    expect(screen.queryByText('Email, phone or password is wrong')).not.toBeInTheDocument()
  })
})
