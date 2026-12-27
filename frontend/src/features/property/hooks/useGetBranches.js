import { useEffect, useState } from 'react'
import { loadBranches } from '../api/branches'


export default function useGetBranches() {
  const [branches, setBranches] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState(null)
  const [reloadCount, setReloadCount] = useState(0)

  useEffect(() => {
    const controller = new AbortController()

    async function fetchBranches() {
      try {
        const result = await loadBranches(controller.signal)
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