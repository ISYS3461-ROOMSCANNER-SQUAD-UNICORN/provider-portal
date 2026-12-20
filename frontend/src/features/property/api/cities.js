import { request } from '../../../shared/api/client.js'

export function getCities(countryCode, signal) {
  return request(`/cities?countryCode=${countryCode}`, { signal })
}