import { act, fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App.jsx'
import { clearSession, setSession } from './shared/api/session.js'

beforeEach(() => setSession('test-access-token', 900))

function connectedBackend() {
  return vi.fn(async (url) => new Response(JSON.stringify(
    url.includes('countries') ? [{ code: 'CA', name: 'Canada' }, { code: 'US', name: 'United States' }] : { status: 'UP' }), { status: 200 }))
}

describe('scaffold workspace', () => {
  it('shows real service-country data only after the API and infrastructure checks succeed', async () => {
    vi.stubGlobal('fetch', connectedBackend())
    render(<MemoryRouter><App /></MemoryRouter>)
    expect(screen.getByRole('status')).toHaveTextContent('Checking')
    expect(await screen.findByText('Canada')).toBeInTheDocument()
    expect(screen.getByText('United States')).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Connected')
  })
  it('supports retry after a backend outage', async () => {
    vi.stubGlobal('fetch', vi.fn().mockRejectedValue(new TypeError('Failed to fetch')))
    render(<MemoryRouter><App /></MemoryRouter>)
    expect(await screen.findByRole('alert')).toHaveTextContent('Could not connect')
    vi.stubGlobal('fetch', connectedBackend())
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Canada')).toBeInTheDocument()
  })
  it('loads the waiting list by default', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('[]')))
    render(<MemoryRouter initialEntries={['/bookings']}><App /></MemoryRouter>)
    expect(screen.getByRole('heading', { name: 'Bookings' })).toBeInTheDocument()
    expect(await screen.findByText(/No bookings in waiting/)).toBeInTheDocument()
  })
})

describe('login', () => {
  it('asks for login, then returns to the page the user wanted', async () => {
    clearSession()
    vi.stubGlobal('fetch', vi.fn(async (url) => new Response(
      url.endsWith('/auth/login') ? '{"accessToken":"new-token","expiresIn":900}' : '[]')))
    render(<MemoryRouter initialEntries={['/bookings']}><App /></MemoryRouter>)
    fireEvent.change(screen.getByLabelText('Email or phone'), { target: { value: 'frontdesk@example.com' } })
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'Harbor12!' } })
    fireEvent.click(screen.getByRole('button', { name: 'Log in' }))
    expect(await screen.findByRole('heading', { name: 'Bookings' })).toBeInTheDocument()
  })
  it('goes back to login when the server refuses the token', async () => {
    vi.stubGlobal('fetch', vi.fn(async () => new Response('', { status: 401 })))
    render(<MemoryRouter initialEntries={['/bookings']}><App /></MemoryRouter>)
    expect(await screen.findByRole('heading', { name: 'Log in' })).toBeInTheDocument()
  })
  it('goes back to login when the 15 minutes are over', () => {
    vi.useFakeTimers()
    try {
      setSession('test-access-token', 900)
      vi.stubGlobal('fetch', vi.fn(async () => new Response('[]')))
      render(<MemoryRouter initialEntries={['/bookings']}><App /></MemoryRouter>)
      act(() => vi.advanceTimersByTime(900_000))
      expect(screen.getByRole('heading', { name: 'Log in' })).toBeInTheDocument()
    } finally {
      vi.useRealTimers()
    }
  })
})
