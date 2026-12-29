import { request } from '../../../shared/api/client.js'

// TODO: Flip to false after backend is on
const USE_MOCK = false

const MOCK_AMENITIES = [
  { code: 'FREE_WIFI', label: 'Free WiFi' },
  { code: 'KITCHEN', label: 'Kitchen' },
  { code: 'WASHING_MACHINE', label: 'Washing machine' }
]

// Get all amenities
export function loadAmenities(signal) {
  if (USE_MOCK) {
    return Promise.resolve(MOCK_AMENITIES)
  }

  return request('/properties/amenities', { signal })
}