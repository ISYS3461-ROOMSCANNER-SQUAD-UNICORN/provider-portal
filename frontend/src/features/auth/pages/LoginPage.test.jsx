import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { login } from '../api/authApi.js'
import LoginPage from './LoginPage.jsx'

vi.mock('../api/authApi.js', () => ({
  login: vi.fn(),
}))

describe('login screen', () => {
  beforeEach(() => vi.clearAllMocks())

  it('shows the shared wrong-credentials message', async () => {
    login.mockRejectedValue({ code: 'AUTHENTICATION_FAILED' })
    render(<MemoryRouter><LoginPage /></MemoryRouter>)

    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Wrong12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByText('Email, phone or password is wrong')).toBeInTheDocument()
  })

  it('submits email and password through the auth API', async () => {
    login.mockResolvedValue({ accessToken: 'token', expiresIn: 900 })
    render(<MemoryRouter initialEntries={['/login']}><LoginPage /></MemoryRouter>)

    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Harbor12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await vi.waitFor(() => expect(login).toHaveBeenCalledWith(
      'frontdesk@example.com', 'Harbor12!'))).toBeTruthy()
  })
})
