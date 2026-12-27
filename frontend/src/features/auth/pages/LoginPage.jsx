import { Link } from 'react-router'
import './AuthPages.css'

export default function LoginPage() {
  return (
    <main className="auth-page">
      <div className="auth">
        <section className="auth-card card">
          <div className="card-body empty">
            <h1>Log in</h1>
            <p>Sign-in is not part of this registration slice yet.</p>
            <Link className="btn btn-primary" to="/register">Create an account</Link>
          </div>
        </section>
      </div>
    </main>
  )
}
