import { useEffect, useState } from 'react'
import { loadDiscountPackages } from '../api/discountPackages'

// Discount packages for the dropdown on the room form
export default function useGetDiscountPackages() {
  const [packages, setPackages] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)

  useEffect(() => {
    const controller = new AbortController()

    async function fetchPackages() {
      try {
        const result = await loadDiscountPackages(controller.signal)
        setPackages(result)
      } catch (err) {
        if (err.name === 'AbortError') return
        setError(err)
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }

    fetchPackages()
    return () => controller.abort()
  }, [])

  return { packages, loading, error }
}
