import { useEffect, useState } from 'react'
import { getServiceCountries } from '../../features/property/index.js'
import { getBackendHealth } from '../../shared/api/health.js'

const initialState = { status: 'loading', countries: [], message: '' }

export function useSetupStatus() {
  const [state, setState] = useState(initialState)
  const [attempt, setAttempt] = useState(0)
  useEffect(() => {
    const controller = new AbortController()
    Promise.all([getServiceCountries(controller.signal), getBackendHealth(controller.signal)])
      .then(([countries, health]) => {
        if (controller.signal.aborted) return
        if (health.status !== 'UP') throw new Error('Infrastructure is not healthy yet.')
        setState({ status: 'ready', countries, message: '' })
      })
      .catch((error) => {
        if (controller.signal.aborted) return
        setState({ status: 'error', countries: [],
          message: error.message || 'The backend could not be reached.' })
      })
    return () => controller.abort()
  }, [attempt])

  function retry() {
    setState(initialState)
    setAttempt((value) => value + 1)
  }
  return { ...state, retry }
}
