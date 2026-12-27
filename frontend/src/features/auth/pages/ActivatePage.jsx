import { useSearchParams, Link } from 'react-router'
import useAccountActivation from '../hooks/useAccountActivation.js'
import './AuthPages.css'

export default function ActivatePage() {
  const [searchParams] = useSearchParams()
  const token = searchParams.get('token') || ''
  const activation = useAccountActivation(token)

  return (
    <main className="auth-page">
      <div className="auth">
        <div className="auth-card">
          <div className="auth-brand">
            <span className="logo" aria-hidden="true"><BedIcon /></span>
            <span>RoomScanner Provider Portal</span>
          </div>
          <section className="card" aria-busy={activation.status === 'activating'}>
            <div className="card-body empty">
              {activation.status === 'activating' && <>
                <span className="ico" aria-hidden="true"><span className="spinner" /></span>
                <h1>Activating your account…</h1>
                <p role="status">This takes a few seconds.</p>
              </>}
              {activation.status === 'done' && <>
                <span className="ico" aria-hidden="true"><CheckIcon /></span>
                <h1>Your account is active</h1>
                <p>Log in with your email or phone and the password you chose.</p>
                <Link className="btn btn-primary" to="/login">Log in</Link>
              </>}
              {activation.status === 'expired' && <>
                <span className="ico" aria-hidden="true"><ClockIcon /></span>
                <h1>This link has expired</h1>
                <p>Activation links work for 24 hours. We’ll send a new link to the email you registered with.</p>
                {activation.message && <p className="err" role="alert">{activation.message}</p>}
                {token
                  ? <button className="btn btn-primary" type="button" onClick={activation.resend}>Send a new link</button>
                  : <Link className="btn btn-primary" to="/register">Register again</Link>}
              </>}
              {activation.status === 'resending' && <>
                <span className="ico" aria-hidden="true"><span className="spinner" /></span>
                <h1>Sending a new link…</h1>
                <p role="status">Please wait while we email you.</p>
              </>}
              {activation.status === 'resent' && <>
                <span className="ico" aria-hidden="true"><MailIcon /></span>
                <h1>We sent a new link</h1>
                <p>Check your email. Older links no longer work.</p>
                <Link className="hint" to="/register">Back to registration</Link>
              </>}
              {activation.status === 'error' && <>
                <span className="ico" aria-hidden="true"><AlertIcon /></span>
                <h1>We couldn’t activate your account</h1>
                <p role="alert">{activation.message}</p>
                <button className="btn btn-primary" type="button" onClick={activation.retry}>Try again</button>
              </>}
            </div>
          </section>
          <p className="auth-foot"><Link to="/register">Back to registration</Link></p>
        </div>
      </div>
    </main>
  )
}

function BedIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <path d="M3 18v-6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v6M3 14h18M5 10V6h5a3 3 0 0 1 3 3v1M3 18v2m18-2v2" />
  </svg>
}

function CheckIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <circle cx="12" cy="12" r="9" /><path d="m8 12 2.5 2.5L16 9" />
  </svg>
}

function ClockIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <circle cx="12" cy="12" r="9" /><path d="M12 7v5l3 2" />
  </svg>
}

function MailIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <path d="M4 6h16v12H4zM4 7l8 6 8-6" />
  </svg>
}

function AlertIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <circle cx="12" cy="12" r="9" /><path d="M12 8v5m0 3h.01" />
  </svg>
}
