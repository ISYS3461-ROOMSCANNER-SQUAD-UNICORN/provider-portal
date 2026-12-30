import { Link } from 'react-router'
import useLogin from '../hooks/useLogin.js'
import './AuthPages.css'

export default function LoginPage() {
  const { identifier, password, status, submit, resend, changeIdentifier, changePassword } = useLogin()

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
                {/* The server finds the account by email, so there is no button after a phone login. */}
                {identifier.includes('@') && (
                  <div style={{ marginTop: 8 }}>
                    <button className="btn btn-sm" type="button" onClick={resend}>Resend activation link</button>
                  </div>
                )}
              </div>
            )}
            {status === 'failed' && (
              <div className="alert alert-danger" role="alert">Something went wrong on our side. Please try again.</div>
            )}
            {status === 'resent' && (
              <p className="alert" role="status">We sent a new link. Check your email.</p>
            )}
            <form className="form" onSubmit={submit} noValidate>
              <div className="field">
                <label htmlFor="login-id">Email or phone</label>
                <input
                  className="input" id="login-id" autoComplete="username"
                  placeholder="frontdesk@harbormist.com" value={identifier}
                  onChange={event => changeIdentifier(event.target.value)}
                />
                <span className="hint">For phone, start with the country code, like +1 212 555 0148.</span>
              </div>
              <div className="field">
                <label htmlFor="login-password">Password</label>
                <input
                  className="input" id="login-password" type="password"
                  autoComplete="current-password" value={password}
                  aria-invalid={status === 'wrong'} aria-describedby={status === 'wrong' ? 'login-error' : undefined}
                  onChange={event => changePassword(event.target.value)}
                />
                {status === 'wrong' && (
                  <span className="err" id="login-error">Email, phone or password is wrong</span>
                )}
              </div>
              <button className="btn btn-primary btn-block" type="submit" disabled={status === 'loading' || status === 'locked'}>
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
