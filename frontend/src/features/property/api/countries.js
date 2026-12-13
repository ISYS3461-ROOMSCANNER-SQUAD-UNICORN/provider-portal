import { request } from '../../../shared/api/client.js'

export function getServiceCountries(signal) {
  return request('/reference/countries', { signal })
}
