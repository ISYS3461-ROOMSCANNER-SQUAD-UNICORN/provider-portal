import { Link } from 'react-router'
import { Archive, Image, ImageOff, Pencil } from 'lucide-react'

const BED_TYPE_LABELS = {
  BUNK_BED: 'Bunk',
  SINGLE_TWIN_BED: 'Single or twin',
  DOUBLE_BED: 'Double',
}

// Convert cents to dollars
function cent2dollar(cents) {
  return `$${(cents / 100).toFixed(2)}`
}

// "1 photo", "3 photos"
function count(number, word) {
  return `${number} ${word}${number === 1 ? '' : 's'}`
}

// Field names follow the backend's list response: GET /properties/branches/{id}/rooms
export function RoomTableRow({ branchId, room, onArchive }) {
  const editPath = `/properties/${branchId}/rooms/${room.id}/edit`

  // Limit to 2 amenities each row
  const shownAmenities = room.amenities.slice(0, 2)
  const hiddenCount = room.amenities.length - shownAmenities.length

  return (
    <tr>
      {/* Room name */}
      <td>
        {/* TODO: Add photos modal here when photo upload is done */}
        <div className="row" style={{ flexWrap: 'nowrap' }}>
          <span className="thumb">
            {room.photoCount > 0 ? <Image aria-hidden="true" /> : <ImageOff aria-hidden="true" />}
          </span>
          <div>
            <Link className="strong" to={editPath}>{room.name}</Link>
            <div className="hint">
              {BED_TYPE_LABELS[room.bedType]} · {count(room.capacity, 'guest')} · {room.photoCount > 0 ? count(room.photoCount, 'photo') : 'No photos'}
            </div>
          </div>
        </div>
      </td>

      {/* Price per night */}
      <td className="r strong">{cent2dollar(room.pricePerNight)}</td>

      {/* Quantity */}
      <td className="r">{room.quantity}</td>

      {/* Amenities */}
      <td>
        <div className="chips">
          {shownAmenities.map((amenity) => <span key={amenity.code} className="tag">{amenity.label}</span>)}
          {hiddenCount > 0 && <span className="tag">+{hiddenCount}</span>}
        </div>
      </td>

      {/* Discount package */}
      {room.discount ? (
        <td>
          <Link to="/discounts"><span className="tag accent">{room.discount.name} · {room.discount.percent}%</span></Link>
        </td>
      ) : (
        <td className="muted">None</td>
      )}

      {/* Action elements */}
      <td className="r">
        <div className="actions">
          <Link className="btn btn-ghost btn-sm icon-btn" to={editPath} aria-label={`Edit ${room.name}`}>
            <Pencil aria-hidden="true" />
          </Link>
          {/* TODO #175: the server can't archive a room yet. Remove "disabled" and the title once it can. */}
          <span title="Archiving a room isn't available yet">
            <button
              type="button"
              className="btn btn-ghost btn-sm icon-btn"
              onClick={() => onArchive(room)}
              aria-label={`Archive ${room.name}`}
              disabled
            >
              <Archive aria-hidden="true" />
            </button>
          </span>
        </div>
      </td>
    </tr>
  )
}
