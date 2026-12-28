import { useEffect, useState } from 'react'
import { getRatingStatistics } from '../api/ratings.js'

const initialState = { status: 'loading', statistics: null, error: null }

export function useRatingStatistics() {
  const [state, setState] = useState(initialState)
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    getRatingStatistics(controller.signal)
      .then((statistics) => {
        if (!controller.signal.aborted) setState({ status: 'ready', statistics, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setState({ status: 'error', statistics: null, error })
      })
    return () => controller.abort()
  }, [attempt])

  function retry() {
    setState(initialState)
    setAttempt((value) => value + 1)
  }
  return { ...state, retry }
}
