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
