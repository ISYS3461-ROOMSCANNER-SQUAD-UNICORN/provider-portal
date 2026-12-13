import { Link } from 'react-router'

export default function FeatureWorkspace({ title, description, slice }) {
  return (
    <section className="panel feature-workspace">
      <span className="eyebrow">{slice} workspace</span>
      <h1>{title}</h1>
      <p className="lead">{description}</p>
      <p>The application shell is ready for this feature’s implementation.</p>
      <Link className="text-link" to="/">Check the local environment →</Link>
    </section>
  )
}
