import { useState } from 'react'
import { useLocation, useNavigate } from 'react-router'
import { login, resendActivation } from '../api/authApi.js'

const STATUS_BY_CODE = {
  ACCOUNT_LOCKED: 'locked',
  ACTIVATION_REQUIRED: 'inactive',
  AUTHENTICATION_FAILED: 'wrong',
  VALIDATION_FAILED: 'wrong',
}

/** status: ready, loading, wrong, locked, inactive, resent or failed. */
export default function useLogin() {
  const navigate = useNavigate()
  const location = useLocation()
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [status, setStatus] = useState('ready')

  function change(setValue, value) {
    setValue(value)
    if (status !== 'loading') setStatus('ready')
  }

  async function submit(event) {
    event.preventDefault()
    setStatus('loading')
    try {
      await login(identifier.trim(), password)
      navigate(location.state?.from ?? '/', { replace: true })
    } catch (failure) {
      setStatus(STATUS_BY_CODE[failure.code] ?? 'failed')
    }
  }

  async function resend() {
    setStatus('loading')
    try {
      await resendActivation({ email: identifier.trim() })
      setStatus('resent')
    } catch {
      setStatus('failed')
    }
  }

  return {
    identifier, password, status, submit, resend,
    changeIdentifier: value => change(setIdentifier, value),
    changePassword: value => change(setPassword, value),
  }
}
