import { useSetupStatus } from '../hooks/useSetupStatus.js'

export default function SetupPage() {
  const { status, countries, message, retry } = useSetupStatus()
  return (
    <>
      <section className="page-heading">
        <span className="eyebrow">Local development</span>
        <h1>One workspace.<br />Ready to build together.</h1>
        <p className="lead">The starting point for the RoomScanner Provider Portal.</p>
      </section>
      <section className="panel connection-panel" aria-labelledby="connection-title">
        <div className="panel-heading">
          <div>
            <span className="eyebrow">Environment check</span>
            <h2 id="connection-title">Frontend → API → infrastructure</h2>
          </div>
          <span className={`status-badge ${status}`} role="status">
            {status === 'ready' ? 'Connected' : status === 'error' ? 'Needs attention' : 'Checking…'}
          </span>
        </div>
        {status === 'loading' && <p>Checking the backend and loading service countries…</p>}
        {status === 'error' && (
          <div role="alert" className="error-panel">
            <h3>Could not connect to the backend</h3>
            <p>{message}</p>
            <p>Check that the backend, PostgreSQL and Redis services are running.</p>
            <button type="button" className="button" onClick={retry}>Try again</button>
          </div>
        )}
        {status === 'ready' && (
          <>
            <p>These countries were loaded from PostgreSQL through the Property module. The backend health check also passed.</p>
            <ul className="country-grid" aria-label="Service countries">
              {countries.map((country) => (
                <li key={country.code} className="country-card">
                  <span className="country-code">{country.code}</span>
                  <strong>{country.name}</strong>
                  <span>Service country</span>
                </li>
              ))}
            </ul>
            <button type="button" className="button secondary" onClick={retry}>Check again</button>
          </>
        )}
      </section>
      <section className="workspace-note">
        <h2>A common foundation for every slice</h2>
        <p>Use the navigation to find your feature workspace. The reference-data connection is implemented; business features will be added by their slice owners.</p>
      </section>
    </>
  )
}
