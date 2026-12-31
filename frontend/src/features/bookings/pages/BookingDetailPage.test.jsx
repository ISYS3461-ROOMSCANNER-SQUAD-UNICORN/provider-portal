import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { expect, it, vi } from 'vitest'
import BookingDetailPage from './BookingDetailPage.jsx'

it('confirms a decline before submitting the decision and shows the pending return payout', async () => {
  const sale = { bookingId: 'sample', bookingStatus: 'PENDING_RECEPTIONIST', totalPaid: { currency: 'USD', amount: 10 } }
  const fetch = vi.fn(async (url, options) => {
    if (url.endsWith('form-token')) return Response.json({ header: 'X-XSRF-TOKEN', token: 'test' })
    if (url.endsWith('decision')) {
      expect(options.headers['X-XSRF-TOKEN']).toBe('test')
      expect(JSON.parse(options.body)).toEqual({ decision: 'DECLINE' })
      return Response.json({ ...sale, bookingStatus: 'CANCELLED', returnPayoutStatus: 'PENDING' })
    }
    return Response.json(sale)
  })
  vi.stubGlobal('fetch', fetch)
  render(<MemoryRouter initialEntries={['/bookings/sample']}><Routes>
    <Route path="/bookings/:id" element={<BookingDetailPage />} />
  </Routes></MemoryRouter>)
  fireEvent.click(await screen.findByRole('button', { name: 'Decline' }))
  expect(fetch).toHaveBeenCalledTimes(1)
  fireEvent.click(screen.getByRole('button', { name: 'Confirm decline' }))
  expect(await screen.findByText('Return payout: PENDING')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Approve booking' })).not.toBeInTheDocument()
})

function showApprovedBooking(checkIn) {
  const sale = { bookingId: 'sample', bookingStatus: 'CONFIRMED', checkIn, propertyTimeZone: 'America/Toronto', totalPaid: { currency: 'USD', amount: 10 } }
  const fetch = vi.fn(async (url, options) => {
    if (url.endsWith('form-token')) return Response.json({ header: 'X-XSRF-TOKEN', token: 'test' })
    if (url.endsWith('decision')) {
      expect(JSON.parse(options.body)).toEqual({ decision: 'CANCEL' })
      return Response.json({ ...sale, bookingStatus: 'CANCELLED', returnPayoutStatus: 'PENDING' })
    }
    return Response.json(sale)
  })
  vi.stubGlobal('fetch', fetch)
  render(<MemoryRouter initialEntries={['/bookings/sample']}><Routes>
    <Route path="/bookings/:id" element={<BookingDetailPage />} />
  </Routes></MemoryRouter>)
  return fetch
}

it('cancels an approved booking only after the confirm step', async () => {
  const fetch = showApprovedBooking('2999-01-01')
  fireEvent.click(await screen.findByRole('button', { name: 'Cancel booking' }))
  fireEvent.click(screen.getByRole('button', { name: 'Keep booking' }))
  expect(fetch).toHaveBeenCalledTimes(1)
  fireEvent.click(screen.getByRole('button', { name: 'Cancel booking' }))
  fireEvent.click(screen.getByRole('button', { name: 'Cancel and refund' }))
  expect(await screen.findByText('Return payout: PENDING')).toBeInTheDocument()
})

it('offers no cancel button from the check-in date', async () => {
  showApprovedBooking('2020-01-01')
  expect(await screen.findByText('Approved bookings can only be cancelled before check-in.')).toBeInTheDocument()
  expect(screen.queryByRole('button', { name: 'Cancel booking' })).not.toBeInTheDocument()
})
