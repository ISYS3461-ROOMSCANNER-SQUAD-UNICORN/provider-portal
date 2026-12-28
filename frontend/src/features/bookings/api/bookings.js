import { request, save } from '../../../shared/api/client.js'

export function getBooking(id, signal) {
  return request(`/bookings/${encodeURIComponent(id)}`, { signal })
}

export function updateBooking(id, action, body) {
  return save(`/bookings/${encodeURIComponent(id)}/${action}`, 'POST', body)
}
