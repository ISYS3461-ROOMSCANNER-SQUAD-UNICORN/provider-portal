import { useEffect, useState } from 'react'
import { loadAmenities } from '../api/amenities'

export default function useGetAmenities() {
  const [amenities, setAmenities] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  useEffect(() => {
    const controller = new AbortController()

    async function fetchAmenities() {
      try {
        const result = await loadAmenities(controller.signal)
        setAmenities(result)
      } catch (err) {
        if (err.name === 'AbortError') return
        setError(err)
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }

    fetchAmenities()
    return () => controller.abort()
  }, [])

  return { amenities, loading, error }
}