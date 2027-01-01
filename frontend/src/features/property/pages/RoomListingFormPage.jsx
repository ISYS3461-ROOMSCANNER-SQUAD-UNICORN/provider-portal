import { useParams } from 'react-router'
import '../property.css'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
import { RoomListingForm } from '../components/RoomListingForm.jsx'
import useGetBranch from '../hooks/useGetBranch'
import useGetRoomListing from '../hooks/useGetRoomListing'

export default function RoomListingFormPage() {
  const { branchId, roomListingId } = useParams()
  const { branch } = useGetBranch(branchId)
  const saved = useGetRoomListing(branchId, roomListingId) // in add mode this loads nothing
  const isEdit = Boolean(roomListingId)
  const roomName = saved.roomListing?.name ?? 'room' // until the room has loaded

  return (
    <div className="property-page">
      <Breadcrumbs
        items={[
          { label: 'Properties', to: '/properties' },
          { label: branch?.name ?? 'Rooms', to: `/properties/${branchId}/rooms` },
          { label: isEdit ? roomName : 'New room' },
        ]}
      />
      <PageHeader
        title={isEdit ? `Edit ${roomName}` : 'Add room'}
        description={(branch ? `${branch.name}. ` : '') + (isEdit
          ? 'Changes apply to new bookings. Existing bookings keep their price.'
          : 'One listing covers all identical rooms, so set how many you have.')}
      />

      {/* key: a different room (or add vs edit) starts a fresh form with no leftover edits */}
      <RoomListingForm key={roomListingId ?? 'new'} saved={saved} />
    </div>
  )
}
