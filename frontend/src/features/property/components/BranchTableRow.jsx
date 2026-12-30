import { Link } from 'react-router'
import { Pencil } from 'lucide-react'
import { Button } from './Button'

// Field names follow the backend's BranchInternalSummary:
// id, name, address, cityId, cityName, countryCode, timeZone (timeZone must be added on the backend)
export function BranchTableRow({ branch }) {
  return (
    <tr className="link">
      <td>
        {branch.name}
        <div className="text-sm text-gray-500">{branch.cityName}, {branch.countryCode}</div>
      </td>
      <td>{branch.address}</td>
      <td>{branch.timeZone}</td>
      <td>
        <div className="flex items-center justify-start gap-2">
          <Button as={Link} to={`/properties/${branch.id}/rooms`} variant="secondary">
            Rooms
          </Button>
          <Link
            to={`/properties/${branch.id}/edit`}
            aria-label={`Edit ${branch.name}`}
            className="inline-flex size-10 items-center justify-center rounded-[10px] text-[#235e55]! hover:bg-[#edf4f0]"
          >
            <Pencil className="size-4" aria-hidden="true" />
          </Link>
        </div>
      </td>
    </tr>
  )
}