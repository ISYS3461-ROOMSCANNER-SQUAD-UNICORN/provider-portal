import { useLocation, useParams } from 'react-router'
import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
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
  const title = roomListingId ? 'Edit room' : 'Add room'

  return (
    <div>
      <FeatureWorkspace 
        title={`${title}:${branchName}`} 
        description={branchAddress} slice="S2" 
      />
      
      {/* key: a different room (or add vs edit) starts a fresh form with no leftover edits */}
      <RoomListingForm key={roomListingId ?? 'new'} />
    </div>
  )
}