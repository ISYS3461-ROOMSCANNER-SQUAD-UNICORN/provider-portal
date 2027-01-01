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

// Plain status-tag look from the mock (.tag.plain): gray fill, dark text
const PLAIN_TAG = 'pp:inline-flex pp:h-[26px] pp:items-center pp:whitespace-nowrap pp:rounded-[6px] pp:bg-tag-bg pp:px-2.5 pp:text-[13px] pp:font-medium pp:text-tag-text'
// Accent tag from the mock (.tag.accent): pink tint, used for the discount
const ACCENT_TAG = 'pp:inline-flex pp:h-[26px] pp:items-center pp:whitespace-nowrap pp:rounded-[6px] pp:bg-accent-tint pp:px-2.5 pp:text-[13px] pp:font-medium pp:text-accent-strong pp:no-underline pp:hover:no-underline'

// Field names follow the backend's list response: GET /properties/branches/{id}/rooms
export function RoomTableRow({
    branchId, branchName, branchAddress,
    room, onArchive
}) {

  // Limit to 2 amenities each row
  const shownAmenities = room.amenities.slice(0, 2)
  const hiddenCount = room.amenities.length - shownAmenities.length

  return (
    <tr>
      {/* Room name */}
      <td>
        {/* TODO: Add photos modal here when photo upload is done */}
        <div className="pp:flex pp:items-center pp:gap-3">
          <span className="pp:flex pp:h-[52px] pp:w-[72px] pp:shrink-0 pp:items-center pp:justify-center pp:rounded-[8px] pp:bg-raised pp:text-text-3">
            {room.photoCount > 0 ? (
              <Image className="pp:size-5" aria-hidden="true" />
            ) : (
              <ImageOff className="pp:size-5" aria-hidden="true" />
            )}
          </span>
          <div>
            <Link to={`/properties/${branchId}/rooms/${room.id}/edit`} state={{ branchName, branchAddress }} className="pp:font-semibold pp:text-text pp:no-underline pp:hover:text-accent-text">
              {room.name}
            </Link>
            <div className="pp:mt-0.5 pp:text-[14px] pp:text-text-3">
              {BED_TYPE_LABELS[room.bedType]} · {room.capacity} guests · {room.photoCount} photos
            </div>
          </div>
        </div>
      </td>

      {/* Price per night */}
      <td className="pp:text-right pp:font-semibold">
        {cent2dollar(room.pricePerNight)}
      </td>

      {/* Quantity */}
      <td className="pp:text-right">{room.quantity}</td>

      {/* Amenities */}
      <td>
        <div className="pp:flex pp:flex-wrap pp:gap-1.5">
          {shownAmenities.map((amenity) => (
            <span key={amenity.code} className={PLAIN_TAG}>
              {amenity.label}
            </span>
          ))}

          {hiddenCount > 0 && <span className={PLAIN_TAG}>+{hiddenCount}</span>}
        </div>
      </td>

      {/* Discount package */}
      <td>
        {room.discount ? (
          <Link to="/discounts" className={ACCENT_TAG}>
            {room.discount.name} · {room.discount.percent}%
          </Link>
        ) : (
          <span className="pp:text-text-2">None</span>
        )}
      </td>

      {/* Action elements */}
      <td>
        <div className="pp:flex pp:items-center pp:justify-end pp:gap-2">
          {/* Edit listing link */}
          <Link
            to={`/properties/${branchId}/rooms/${room.id}/edit`}
            state={{ branchName }}
            aria-label={`Edit ${room.name}`}
            className="pp:inline-flex pp:size-10 pp:items-center pp:justify-center pp:rounded-[10px] pp:text-accent-text pp:hover:bg-fill"
          >
            <Pencil className="pp:size-4" aria-hidden="true" />
          </Link>

          {/* Archive listing button */}
          <button
            type="button"
            onClick={() => onArchive(room)}
            aria-label={`Archive ${room.name}`}
            className="pp:inline-flex pp:size-10 pp:items-center pp:justify-center pp:rounded-[10px] pp:text-accent-text pp:hover:bg-fill"
          >
            <Archive className="pp:size-4" aria-hidden="true" />
          </button>
        </div>
      </td>
    </tr>
  )
}
