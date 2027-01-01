import { useLocation, useParams } from 'react-router'
import '../property.css'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
import { RoomListingForm } from '../components/RoomListingForm.jsx'
import useGetBranch from '../hooks/useGetBranch'

export default function RoomListingFormPage() {
  const { branchId, roomListingId } = useParams()
  // The list page sends the branch name along when it links here.
  // After refresh or a typed URL there is no state, so fetch the branch instead.
  const location = useLocation()
  const passedName = location.state?.branchName
  const passedAddress = location.state?.branchAddress

  // Passing undefined as the id makes the hook skip the request
  const { branch } = useGetBranch(passedName ? undefined : branchId)
  const branchName = passedName ?? branch?.name
  const branchAddress = passedAddress ?? branch?.address
  const isEdit = Boolean(roomListingId)
  const title = isEdit ? 'Edit room' : 'Add room'
  const description = isEdit
    ? `${branchName ?? ''}. Changes apply to new bookings. Existing bookings keep their price.`
    : `${branchName ?? ''}. One listing covers all identical rooms, so set how many you have.`

  return (
    <div className="pp-root pp:flex pp:flex-col pp:gap-6">
      <Breadcrumbs
        items={[
          { label: 'Properties', to: '/properties' },
          { label: branchName ?? 'Rooms', to: `/properties/${branchId}/rooms` },
          { label: title },
        ]}
      />
      <PageHeader title={title} description={branchName ? description : branchAddress} />

      {/* key: a different room (or add vs edit) starts a fresh form with no leftover edits */}
      <RoomListingForm key={roomListingId ?? 'new'} />
    </div>
  )
}
