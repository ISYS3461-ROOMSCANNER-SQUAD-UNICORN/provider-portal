import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it, vi } from 'vitest'
import App from './App.jsx'

vi.mock('./features/auth/api/authApi.js', () => ({
  getAccessToken: vi.fn(() => 'test-access-token'),
}))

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
