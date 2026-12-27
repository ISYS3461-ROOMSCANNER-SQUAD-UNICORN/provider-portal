import { Link } from 'react-router'

export default function AccountsPage() {
  return (
    <section className="panel feature-workspace">
      <span className="eyebrow">S1 workspace</span>
      <h1>Accounts</h1>
      <p className="lead">Create and activate your provider account.</p>
      <Link className="button" to="/register">Create account</Link>
    </section>
  )
}
