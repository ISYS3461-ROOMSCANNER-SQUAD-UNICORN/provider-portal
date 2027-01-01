import { Link } from 'react-router'
import { ChevronRight } from 'lucide-react'

// Replaces the old FeatureWorkspace header crumb. items: [{ label, to? }]
// The last item is always rendered as the current page (bold, no link).
export function Breadcrumbs({ items }) {
  return (
    <nav aria-label="Breadcrumb" className="pp:flex pp:flex-wrap pp:items-center pp:gap-2 pp:text-[16px] pp:text-text-2">
      {items.map((item, index) => {
        const isLast = index === items.length - 1
        return (
          <span key={index} className="pp:flex pp:items-center pp:gap-2">
            {index > 0 && <ChevronRight className="pp:size-3.5 pp:text-text-3" aria-hidden="true" />}
            {!isLast && item.to ? (
              <Link to={item.to} className="pp:text-text-2 pp:no-underline pp:hover:underline">
                {item.label}
              </Link>
            ) : (
              <span className={isLast ? 'pp:font-semibold pp:text-text' : undefined}>{item.label}</span>
            )}
          </span>
        )
      })}
    </nav>
  )
}
