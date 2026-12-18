import { useEffect, useState } from 'react'
// import loadCities from "../api/countryCities"

// TODO: DELETE after backend is on
// TODO: DELETE after backend is on
const MOCK_CITIES = [
  { "id": 1, name: 'New York', "timezone": 'America/New_York', "countryCode": 'US' },
  { "id": 2, name: 'Newark', "timezone": 'America/New_York', "countryCode": 'US' },
  { "id": 3, name: 'Vancouver', "timezone": 'America/Vancouver', "countryCode": 'CA' },
  { "id": 4, name: 'Toronto', "timezone": 'America/Toronto', "countryCode": 'CA' },
]

// Each city looks like: { id: 1, name: 'New York', timezone: 'America/New_York', countryCode: 'US' }
export default function useGetCities(countryCode) {
  const [cities, setCities] = useState([])

  let ignore = false
  async function fetchCities() {
    try {
      // TODO: UNCOMMENT after backend is up
      // const result = await loadCities(countryCode)
      // TODO: DELETE after backend is up
      const result = MOCK_CITIES.filter((city) => city.countryCode === countryCode)

      if (!ignore) setCities(result)
    } catch (error) {
      console.error('Could not load cities', error)
    }
  }

  useEffect(() => {
    // No country chosen yet, so there are no cities to show
    if (!countryCode) {
      setCities([])
      return
    }

    // If the country changes while loading, ignore the old result
    ignore = false

    fetchCities()

    return () => {
      ignore = true
    }
  }, [countryCode])

  return { cities }
}
