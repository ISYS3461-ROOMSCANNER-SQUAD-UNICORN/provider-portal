import { useState } from 'react'
import { registerAccount, resendActivation } from '../api/authApi.js'

export default function useAccountRegistration() {
  const [status, setStatus] = useState('ready')
  const [email, setEmail] = useState('')
  const [fieldErrors, setFieldErrors] = useState({})
  const [formError, setFormError] = useState('')
  const [duplicateEmail, setDuplicateEmail] = useState(false)

  async function submit(account) {
    setStatus('submitting')
    setFieldErrors({})
    setFormError('')
    setDuplicateEmail(false)
    try {
      await registerAccount(account)
      setEmail(account.email)
      setStatus('sent')
    } catch (error) {
      const details = Array.isArray(error.details) ? error.details : []
      const errors = Object.fromEntries(details.map(({ field, message }) => [field, message]))
      const duplicate = errors.email?.toLowerCase().includes('already registered') ?? false
      setFieldErrors(errors)
      setDuplicateEmail(duplicate)
      setFormError(details.length ? '' : error.message || 'We could not create your account. Try again.')
      setStatus('ready')
    }
  }

  async function resend() {
    setStatus('resending')
    setFormError('')
    try {
      await resendActivation({ email })
      setStatus('resent')
    } catch (error) {
      setFormError(error.message || 'We could not send a new link. Try again.')
      setStatus('sent')
    }
  }

  function reset() {
    setStatus('ready')
    setEmail('')
    setFieldErrors({})
    setFormError('')
    setDuplicateEmail(false)
  }

  return { status, email, fieldErrors, formError, duplicateEmail, submit, resend, reset }
}
