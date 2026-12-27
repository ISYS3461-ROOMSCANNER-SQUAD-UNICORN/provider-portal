import { request } from '../../../shared/api/client.js'

// Mock values in case backend is not working
const USE_MOCK = true
let MOCK_RESULT = [{
    "code": 'US', "name": 'USA'
}, {
    "code": 'CA', "name": 'Canada'
}]

export function getServiceCountries(signal) {
  return USE_MOCK ? MOCK_RESULT : request('/reference/countries', { signal })
}
