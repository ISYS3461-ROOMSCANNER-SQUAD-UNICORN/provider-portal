import { Fragment } from 'react'
import { Link } from 'react-router'

// items: [{ label, to? }]. The last item is the current page (bold, no link).
export function Breadcrumbs({ items }) {
  return (
    <nav className="crumbs" aria-label="Breadcrumb">
      {items.map(({ label, to }, index) => (
        <Fragment key={index}>
          {index > 0 && <span aria-hidden="true">›</span>}
          {to ? <Link to={to}>{label}</Link> : <b aria-current="page">{label}</b>}
        </Fragment>
      ))}
    </nav>
  )
}
