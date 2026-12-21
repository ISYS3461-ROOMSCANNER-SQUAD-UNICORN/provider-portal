import { useEffect, useState } from 'react'
import { getCities } from '../api/cities'

export default function useGetCities(countryCode) {
  const [cities, setCities] = useState([])

  useEffect(() => {
    if (!countryCode) {
      return
    }

    const controller = new AbortController()

    async function fetchCities() {
      try {
        const result = await getCities(countryCode, controller.signal)
        setCities(result)
      } catch (error) {
        if (error.name === 'AbortError') return

        console.error('Could not load cities', error)
      }
    }

    fetchCities()

    return () => {
      controller.abort()
    }
  }, [countryCode])

  return { cities: countryCode ? cities : [] }
}