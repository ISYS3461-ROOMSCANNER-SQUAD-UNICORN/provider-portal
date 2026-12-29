import { Link } from 'react-router'
import { Archive, Pencil } from 'lucide-react'
import { Button } from './Button'

const BED_TYPE_LABELS = {
  BUNK_BED: 'Bunk',
  SINGLE_TWIN_BED: 'Single or twin',
  DOUBLE_BED: 'Double',
}

// Convert cents to dollars
function cent2dollar(cents) {
  return `$${(cents / 100).toFixed(2)}`
}

// Field names follow the backend's list response: GET /properties/branches/{id}/rooms
export function RoomTableRow({ 
    branchId, branchName, branchAddress, 
    room, onArchive 
}) {

  // Limit to 2 amenities each row
  const shownAmenities = room.amenityCodes.slice(0, 2)
  const hiddenCount = room.amenityCodes.length - shownAmenities.length

  return (
    <tr>
      {/* Room name */}
      <td>
        {/* TODO: Add photos modal here when photo upload is done */}
        <Link to={`/properties/${branchId}/rooms/${room.id}/edit`} state={{ branchName, branchAddress }} className="font-semibold">
          {room.name}
        </Link>
        <div className="hint">
          {BED_TYPE_LABELS[room.bedType]} · {room.capacity} guests · {room.photoCount} photos
        </div>
      </td>

      {/* Price per night */}
      <td className="font-semibold">
        {cent2dollar(room.pricePerNight)}
      </td>

      {/* Quantity */}
      <td>{room.quantity}</td>

      {/* Amenities */}
      <td>
        <div className="flex flex-wrap gap-1">

          {shownAmenities.map((amenityCode) => (
            <span key={amenityCode} className="rounded-full bg-[#235e55] px-2.5 py-0.5 text-sm text-white">
              {amenityCode}
            </span>
          ))}

          {hiddenCount > 0 && (
            <span className="rounded-full bg-[#235e55] px-2.5 py-0.5 text-sm text-white">+{hiddenCount}</span>
          )}
        </div>
      </td>

      {/* Discount package */}
      <td>
        {room.discount ? (
          <Link to="/discounts" className="rounded-full bg-[#edf4f0] px-2.5 py-0.5 text-sm font-medium no-underline">
            {room.discount.name} · {room.discount.percent}%
          </Link>
        ) : (
          <span className="text-gray-500">None</span>
        )}
      </td>

      {/* Action elements */}
      <td>
        <div className="flex items-center justify-start gap-2">
          {/* Edit listing link */}
          <Link
            to={`/properties/${branchId}/rooms/${room.id}/edit`}
            state={{ branchName }}
            aria-label={`Edit ${room.name}`}
            className="inline-flex size-10 items-center justify-center rounded-[10px] text-[#235e55]! hover:bg-[#edf4f0]"
          >
            <Pencil className="size-4" aria-hidden="true" />
          </Link>

          {/* Archive listing button */}
          <button
            type="button"
            onClick={() => onArchive(room)}
            aria-label={`Archive ${room.name}`}
            className="inline-flex size-10 items-center justify-center rounded-[10px] text-[#235e55]! hover:bg-[#edf4f0]"
          >
            <Archive className="size-4" aria-hidden="true" />
          </button>
        </div>
      </td>
    </tr>
  )
}
