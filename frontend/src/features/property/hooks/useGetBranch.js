import { useEffect, useState } from 'react'
import { loadBranch } from '../api/branches'

// TODO: Flip to true after backend is on
const USE_MOCK = false
const MOCK_BRANCH = {
  id: '00000000-0000-0000-0000-000000000001',
  name: 'Seattle Downtown',
  address: '1 Pike St, Seattle, WA',
  countryCode: 'US',
  cityId: '00000000-0000-0000-0000-000000000002',
  cityName: 'Seattle',
  timeZone: 'America/Los_Angeles',
}

export default function useGetBranch(branchId) {
  const [branch, setBranch] = useState(null)
  const [loading, setLoading] = useState(Boolean(branchId))
  const [error, setError] = useState(null)

  useEffect(() => {
    // "Add branch" page: there is nothing to load.
    if (!branchId) return

    const controller = new AbortController()

    async function fetchBranch() {
      try {
        const result = USE_MOCK ? 
          MOCK_BRANCH : 
          await loadBranch(branchId, controller.signal)
        setBranch(result)
      } catch (err) {
        if (err.name === 'AbortError') return
        setError(err)
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }

    fetchBranch()
    return () => controller.abort()
  }, [branchId])

  // Without an id (add mode) always report "no branch, not loading".
  return {
    branch: branchId ? branch : null,
    loading: branchId ? loading : false,
    error: branchId ? error : null,
  }
}