import { useEffect, useRef, useState } from 'react'
import { activateAccount, resendActivation } from '../api/authApi.js'

export default function useAccountActivation(token) {
  const [activation, setActivation] = useState(() => ({
    token, status: token ? 'activating' : 'expired', message: '',
  }))
  const [attempt, setAttempt] = useState(0)
  const requestRef = useRef(null)
  const status = token && activation.token === token ? activation.status : token ? 'activating' : 'expired'
  const message = activation.token === token ? activation.message : ''

  useEffect(() => {
    if (!token) return undefined

    if (!requestRef.current || requestRef.current.token !== token) {
      requestRef.current = { token, promise: activateAccount({ token }) }
    }
    let current = true
    requestRef.current.promise
      .then(() => { if (current) setActivation({ token, status: 'done', message: '' }) })
      .catch(error => {
        if (!current) return
        if (error.status === 410 || error.code === 'ACTIVATION_LINK_EXPIRED') {
          setActivation({ token, status: 'expired', message: '' })
        } else {
          setActivation({
            token, status: 'error',
            message: error.message || 'We could not activate your account. Try again.',
          })
        }
      })
    return () => { current = false }
  }, [token, attempt])

  async function resend() {
    if (!token) return
    setActivation({ token, status: 'resending', message: '' })
    try {
      await resendActivation({ activationToken: token })
      setActivation({ token, status: 'resent', message: '' })
    } catch (error) {
      setActivation({
        token, status: 'expired',
        message: error.message || 'We could not send a new link. Try again.',
      })
    }
  }

  function retry() {
    requestRef.current = null
    setActivation({ token, status: 'activating', message: '' })
    setAttempt(value => value + 1)
  }

  return { status, message, resend, retry }
}
