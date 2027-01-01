// Title and description on the left, page buttons on the right, wrapping on narrow screens.
export function PageHeader({ title, description, actions }) {
  return (
    <div className="page-head">
      <div>
        <h1>{title}</h1>
        {description && <p className="sub">{description}</p>}
      </div>
      {actions && <div className="actions">{actions}</div>}
    </div>
  )
}
