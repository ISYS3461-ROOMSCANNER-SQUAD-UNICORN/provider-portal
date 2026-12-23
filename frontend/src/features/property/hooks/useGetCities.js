import { useEffect, useState } from 'react'
import { getCities } from '../api/cities'

export default function useGetCities(countryCode) {
  const [cities, setCities] = useState([])
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!countryCode) {
      return
    }

    const controller = new AbortController()

    async function fetchCities() {
      try {
        const result = await getCities(countryCode, controller.signal)
        setCities(result)
        setError(null) // A later country that loads fine clears an earlier failure
      } catch (err) {
        if (err.name === 'AbortError') return

        setError(err)
      }
    }

    fetchCities()

    return () => {
      controller.abort()
    }
  }, [countryCode])

  return { 
    cities: countryCode ? cities : [], 
    error 
  }
}