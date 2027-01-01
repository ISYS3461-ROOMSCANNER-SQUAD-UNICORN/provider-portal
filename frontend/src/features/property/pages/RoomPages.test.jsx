import { fireEvent, render, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { expect, it, vi } from 'vitest'
import RoomListingFormPage from './RoomListingFormPage.jsx'
import RoomListingPage from './RoomListingPage.jsx'

const branch = { id: 'b1', name: 'Midtown', address: '245 W 44th St', timeZone: 'America/New_York' }
const wifi = { code: 'FREE_WIFI', label: 'Free WiFi' }
const kitchen = { code: 'KITCHEN', label: 'Kitchen' }
const room = {
  id: 'r1', name: 'Deluxe King', bedType: 'DOUBLE_BED', capacity: 3, pricePerNight: 12050, quantity: 8,
  description: '', photoCount: 0, amenities: [wifi], discount: { id: 'd1', name: 'Premium Member', percent: 10 },
}

// Opens a page on a fake server. onSave gets each save and returns the server's reply.
function open(path, { rooms = () => Response.json([room]), onSave } = {}) {
  vi.stubGlobal('fetch', vi.fn(async (url, options) => {
    if (url.endsWith('form-token')) return Response.json({ header: 'X-XSRF-TOKEN', token: 'test' })
    if (options.method) return onSave(options.method, url, JSON.parse(options.body))
    if (url.endsWith('/amenities')) return Response.json([kitchen, wifi])
    if (url.endsWith('/rooms')) return rooms()
    if (url.endsWith('/rooms/r1')) return Response.json(room)
    return Response.json(branch)
  }))
  render(<MemoryRouter initialEntries={[path]}><Routes>
    <Route path="/properties/:branchId/rooms" element={<RoomListingPage />} />
    <Route path="/properties/:branchId/rooms/new" element={<RoomListingFormPage />} />
    <Route path="/properties/:branchId/rooms/:roomListingId/edit" element={<RoomListingFormPage />} />
  </Routes></MemoryRouter>)
}

const type = (label, value) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

it('lists the rooms of a branch, with archiving turned off', async () => {
  open('/properties/b1/rooms')
  expect(await screen.findByRole('link', { name: 'Deluxe King' })).toBeInTheDocument()
  expect(screen.getByText('$120.50')).toBeInTheDocument()
  expect(screen.getByText('Double · 3 guests · No photos')).toBeInTheDocument()
  expect(screen.getByText('Premium Member · 10%')).toBeInTheDocument()
  expect(screen.getByRole('button', { name: 'Archive Deluxe King' })).toBeDisabled()
})

it('loads the rooms again after an error', async () => {
  const rooms = vi.fn(() => Response.json([])).mockImplementationOnce(() => new Response('{}', { status: 500 }))
  open('/properties/b1/rooms', { rooms })
  expect(await screen.findByRole('alert')).toHaveTextContent("Couldn't load rooms for this branch.")
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
  expect(await screen.findByText('No rooms in this branch')).toBeInTheDocument()
})

it('checks the fields, then saves a new room with the price in cents and its amenities', async () => {
  const onSave = vi.fn(() => new Response(null, { status: 204 }))
  open('/properties/b1/rooms/new', { onSave })
  await screen.findByText('Details')
  type(/Quantity/, '0')
  fireEvent.click(screen.getByRole('button', { name: 'Save room' }))
  expect(screen.getByRole('alert')).toHaveTextContent('4 fields need fixing.')
  expect(screen.getByText('Quantity must be at least 1.')).toBeInTheDocument()
  expect(onSave).not.toHaveBeenCalled()

  type(/Room name/, ' Twin Room ')
  type(/Room type/, 'SINGLE_TWIN_BED')
  type(/Price per night/, '19.99')
  type(/Quantity/, '6')
  fireEvent.click(screen.getByRole('button', { name: 'Kitchen' }))
  fireEvent.click(screen.getByRole('button', { name: 'Save room' }))
  expect(await screen.findByText('Twin Room saved.')).toBeInTheDocument()
  expect(onSave).toHaveBeenCalledWith('POST', '/api/v1/properties/branches/b1/rooms', {
    name: 'Twin Room', bedType: 'SINGLE_TWIN_BED', pricePerNight: 1999, quantity: 6, capacity: 2,
    description: '', amenityCodes: ['KITCHEN'], discountPackageId: null,
  })
})

it('keeps the discount of a room, and says in plain words that too many rooms are booked', async () => {
  const onSave = vi.fn(() => Response.json({ detail: 'ROOM_HAS_UPCOMING_BOOKINGS: lower the quantity' }, { status: 409 }))
  open('/properties/b1/rooms/r1/edit', { onSave })
  expect(await screen.findByRole('heading', { name: 'Edit Deluxe King' })).toBeInTheDocument()
  await screen.findByText('Details')
  type(/Quantity/, '1')
  fireEvent.click(screen.getByRole('button', { name: 'Save changes' }))
  const alert = await screen.findByRole('alert')
  expect(alert).toHaveTextContent('More rooms than this are already booked.')
  expect(alert).not.toHaveTextContent('ROOM_HAS_UPCOMING_BOOKINGS')
  expect(onSave).toHaveBeenCalledWith('PUT', '/api/v1/properties/branches/b1/rooms/r1',
    expect.objectContaining({ quantity: 1, pricePerNight: 12050, amenityCodes: ['FREE_WIFI'], discountPackageId: 'd1' }))
})
