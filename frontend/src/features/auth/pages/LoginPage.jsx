import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { HttpError } from '../../../shared/api/client.js'
import { login } from '../api/authApi.js'
import './AuthPages.css'

export default function LoginPage() {
  const navigate = useNavigate()
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [status, setStatus] = useState('ready')
  const [error, setError] = useState('')

  async function submit(event) {
    event.preventDefault()
    setError('')
    if (!identifier.trim()) {
      setStatus('wrong')
      setError('Email, phone or password is wrong')
      return
    }
    setStatus('loading')
    try {
      await login(identifier.trim(), password)
      setStatus('ready')
      navigate('/', { replace: true })
    } catch (failure) {
      if (failure instanceof HttpError && failure.code === 'ACCOUNT_LOCKED') {
        setStatus('locked')
        setError('Too many attempts. Try again in 15 minutes.')
      } else if (failure instanceof HttpError && failure.code === 'ACTIVATION_REQUIRED') {
        setStatus('inactive')
      } else {
        setStatus('wrong')
        setError('Email, phone or password is wrong')
      }
    }
  }

  function identifierChange(value) {
    setIdentifier(value)
    if (status !== 'loading') setStatus('ready')
  }

  function passwordChange(value) {
    setPassword(value)
    if (status !== 'loading') setStatus('ready')
  }

  return (
    <main className="auth-page">
      <div className="auth">
        <section className="auth-card card">
          <div className="card-body stack">
            <div>
              <h1>Log in</h1>
              <p className="sub muted">Manage bookings, rooms and payouts for your hotel.</p>
            </div>
            {status === 'locked' && (
              <div className="alert alert-danger" role="alert">
                <strong>Too many attempts. Try again in 15 minutes.</strong>{' '}
                We paused log in for this account to keep it safe.
              </div>
            )}
            {status === 'inactive' && (
              <div className="alert alert-danger" role="alert">
                <strong>Activate your account first.</strong> Open the link we emailed to you.
              </div>
            )}
            <form className="form" onSubmit={submit} noValidate>
              <div className="field">
                <label htmlFor="login-id">Email or phone</label>
                <input
                  className="input" id="login-id" autoComplete="username"
                  placeholder="frontdesk@harbormist.com" value={identifier}
                  onChange={event => identifierChange(event.target.value)}
                />
                <span className="hint">For phone, start with the country code, like +1 212 555 0148.</span>
              </div>
              <div className="field">
                <label htmlFor="login-password">Password</label>
                <input
                  className="input" id="login-password" type="password"
                  autoComplete="current-password" value={password}
                  aria-invalid={status === 'wrong'} aria-describedby={status === 'wrong' ? 'login-error' : undefined}
                  onChange={event => passwordChange(event.target.value)}
                />
                {status === 'wrong' && error && (
                  <span className="err" id="login-error">{error}</span>
                )}
              </div>
              <button className="btn btn-primary btn-block" type="submit" disabled={status === 'loading'}>
                {status === 'loading' ? 'Logging in…' : 'Log in'}
              </button>
            </form>
          </div>
        </section>
        <p className="auth-foot">New to RoomScanner? <Link to="/register">Create an account</Link></p>
      </div>
    </main>
  )
}
