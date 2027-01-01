import { Link } from 'react-router'
import { Pencil } from 'lucide-react'
import { Button } from './Button'

// Field names follow the backend's BranchInternalSummary:
// id, name, address, cityId, cityName, countryCode, timeZone (timeZone must be added on the backend)
export function BranchTableRow({ branch }) {
  return (
    <tr>
      <td>
        <span className="pp:font-semibold pp:text-text">{branch.name}</span>
        <div className="pp:mt-0.5 pp:text-[14px] pp:text-text-3">{branch.cityName}, {branch.countryCode}</div>
      </td>
      <td className="pp:text-text">{branch.address}</td>
      <td className="pp:text-text-2">{branch.timeZone}</td>
      <td>
        <div className="pp:flex pp:items-center pp:justify-end pp:gap-2">
          <Button as={Link} to={`/properties/${branch.id}/rooms`} variant="secondary" size="sm">
            View rooms
          </Button>
          <Link
            to={`/properties/${branch.id}/edit`}
            aria-label={`Edit ${branch.name}`}
            className="pp:inline-flex pp:size-10 pp:items-center pp:justify-center pp:rounded-[10px] pp:text-accent-text pp:hover:bg-fill"
          >
            <Pencil className="pp:size-4" aria-hidden="true" />
          </Link>
        </div>
      </td>
    </tr>
  )
}
