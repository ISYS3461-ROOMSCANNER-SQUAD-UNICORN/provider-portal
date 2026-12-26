import { useEffect, useState } from 'react'
import { loadBranches } from '../api/branches'

// TODO: Flip to true after backend is on
const USE_MOCK = false
const MOCK_BRANCHES = [{
    "id": "1",
    "name": "Test branch 1",
    "address": "123 Test Ave",
    "cityName": "Test City",
    "countryCode": "US",
    "timeZone": "America/Test",
}, {
    "id": "2",
    "name": "Test branch 2",
    "address": "321 Test Ave",
    "cityName": "Test City",
    "countryCode": "US",
    "timeZone": "America/Test",
}]

export default function useGetBranches() {
  const [branches, setBranches] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [reloadCount, setReloadCount] = useState(0)

  useEffect(() => {
    const controller = new AbortController()

    async function fetchBranches() {
      try {
        const result = USE_MOCK ? 
            MOCK_BRANCHES :
            await loadBranches(controller.signal)
        setBranches(result)
      } catch (err) {
        if (err.name === 'AbortError') return
        setError(err)
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }

    fetchBranches()
    return () => controller.abort()
  }, [reloadCount])

  // "Try again" button: show the loading state again, then re-run the effect.
  function retry() {
    setLoading(true)
    setError(null)
    setReloadCount((count) => count + 1)
  }

  return { branches, loading, error, retry }
}