import { request } from '../../../shared/api/client.js'

// TODO: Flip to false after backend is on
const USE_MOCK = false

const MOCK_CITIES = [
  {
    id: "1",
    countryCode: "US",
    name: "Test City US",
    timeZone: "America/Test"
  },
  {
    id: "2",
    countryCode: "CA",
    name: "Test City CA",
    timeZone: "Canada/Test"
  }
]

export function getCities(countryCode, signal) {
  if (USE_MOCK) {
    return Promise.resolve(
      MOCK_CITIES.filter(
        (city) => city.countryCode === countryCode
      )
    )
  }

  return request(
    `/cities?countryCode=${encodeURIComponent(countryCode)}`,
    { signal }
  )
}