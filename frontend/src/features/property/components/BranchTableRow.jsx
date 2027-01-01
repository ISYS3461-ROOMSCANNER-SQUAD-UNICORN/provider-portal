import { Link, useNavigate } from 'react-router'
import { Pencil } from 'lucide-react'

// Field names follow the backend's BranchInternalSummary
export function BranchTableRow({ branch }) {
  const navigate = useNavigate()
  const roomsPath = `/properties/${branch.id}/rooms`

  // The whole row opens the rooms, except its own links
  function openRooms(e) {
    if (!e.target.closest('a')) navigate(roomsPath)
  }

  return (
    <tr className="link" onClick={openRooms}>
      <td>
        <Link className="strong" to={roomsPath}>{branch.name}</Link>
        <div className="hint">{branch.cityName}, {branch.countryName}</div>
      </td>
      <td>{branch.address}</td>
      <td className="muted">{branch.timeZone}</td>
      {/* TODO: show the number once the branch list returns it */}
      <td className="r muted" title="The number of rooms isn't available yet">—</td>
      <td className="r">
        <div className="actions">
          <Link className="btn btn-sm" to={roomsPath}>View rooms</Link>
          <Link className="btn btn-ghost btn-sm icon-btn" to={`/properties/${branch.id}/edit`} aria-label={`Edit ${branch.name}`}>
            <Pencil aria-hidden="true" />
          </Link>
        </div>
      </td>
    </tr>
  )
}
