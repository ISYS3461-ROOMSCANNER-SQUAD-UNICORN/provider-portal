import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { activateAccount, resendActivation } from '../api/authApi.js'
import { HttpError } from '../../../shared/api/client.js'
import ActivatePage from './ActivatePage.jsx'

vi.mock('../api/authApi.js', () => ({
  registerAccount: vi.fn(),
  activateAccount: vi.fn(),
  resendActivation: vi.fn(),
}))

describe('activation screen', () => {
  beforeEach(() => vi.clearAllMocks())

  it('activates the token from the email URL', async () => {
    activateAccount.mockResolvedValue(null)
    render(<MemoryRouter initialEntries={['/activate?token=activation-token']}><ActivatePage /></MemoryRouter>)

    expect(await screen.findByRole('heading', { name: 'Your account is active' })).toBeInTheDocument()
    expect(activateAccount).toHaveBeenCalledWith({ token: 'activation-token' })
  })

  it('lets a receptionist request a fresh link from an expired activation URL', async () => {
    activateAccount.mockRejectedValue(new HttpError(410, 'This activation link is invalid or has expired.', 'ACTIVATION_LINK_EXPIRED'))
    resendActivation.mockResolvedValue(null)
    render(<MemoryRouter initialEntries={['/activate?token=expired-token']}><ActivatePage /></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: 'Send a new link' }))
    expect(await screen.findByRole('heading', { name: 'We sent a new link' })).toBeInTheDocument()
    expect(resendActivation).toHaveBeenCalledWith({ activationToken: 'expired-token' })
  })
})
