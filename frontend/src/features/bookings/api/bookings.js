import { request } from '../../../shared/api/client.js'

export function getBooking(id, signal) {
  return request(`/bookings/${encodeURIComponent(id)}`, { signal })
}

export async function updateBooking(id, action, body) {
  const { header, token } = await request('/bookings/form-token')
  return request(`/bookings/${encodeURIComponent(id)}/${action}`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', [header]: token },
    body: JSON.stringify(body),
  })
}
