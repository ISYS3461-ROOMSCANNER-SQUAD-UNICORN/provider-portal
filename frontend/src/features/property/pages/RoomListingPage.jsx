import { Link, useParams } from 'react-router'
import FeatureWorkspace from '../../../shared/components/FeatureWorkspace.jsx'
import { Alert } from '../components/Alert.jsx'
import { ArchiveRoomDialog } from '../components/ArchiveRoomDialog.jsx'
import { Button } from '../components/Button.jsx'
import { RoomTable } from '../components/RoomTable.jsx'
import useArchiveRoomListing from '../hooks/useArchiveRoomListing'
import useGetBranch from '../hooks/useGetBranch'
import useGetRoomListings from '../hooks/useGetRoomListings'

export default function RoomListingPage() {
  // Owning branch's info
  const { branchId } = useParams()
  const { branch } = useGetBranch(branchId)

  // Get room listings
  const { roomListings, loading, error, retry, removeRoom } = useGetRoomListings(branchId)

  // Room listing archiving
  const archive = useArchiveRoomListing(branchId, removeRoom)
  const roomArchiveResult = archive.result // Result from archiving a room

  return (
    <div className="flex flex-col gap-6">
      <FeatureWorkspace
        title={branch?.name ?? 'Rooms'}
        description="{branch?.address}"
        slice="S2"
      />

      {/* Buttons */}
      <div className="flex justify-end gap-3">
        <Button as={Link} to={`/properties/${branchId}/edit`} variant="secondary">
          Edit branch
        </Button>
        <Button as={Link} to={`/properties/${branchId}/rooms/new`} 
                state={{ branchName: branch?.name, branchAddress: branch?.address }}>
          Add room
        </Button>
      </div>

      {/* Archive result message */}
      {roomArchiveResult?.type === 'archived' && (
        <Alert variant="success" title={`${roomArchiveResult.roomName} archived.`} onDismiss={archive.clearResult}>
          It no longer shows in search. Past bookings still show it.
        </Alert>
      )}
      {roomArchiveResult?.type === 'blocked' && (
        <Alert title={`Couldn't archive ${roomArchiveResult.roomName}.`} onDismiss={archive.clearResult}>
          This room has upcoming bookings. Cancel or finish them first. <Link to="/bookings">View bookings</Link>
        </Alert>
      )}
      {roomArchiveResult?.type === 'failed' && (
        <Alert title={`Couldn't archive ${roomArchiveResult.roomName}.`} onDismiss={archive.clearResult}>
          Check your connection and try again.
        </Alert>
      )}

      {/* Table: rooms */}
      <RoomTable
        branchId={branchId}
        branchName={branch?.name}
        branchAddress={branch?.address}
        rooms={roomListings}
        loading={loading}
        error={error}
        retry={retry}
        onArchive={archive.askToArchive}
      />

      <ArchiveRoomDialog
        room={archive.target}
        archiving={archive.loading}
        onCancel={archive.cancel}
        onConfirm={archive.confirm}
      />
    </div>
  )
}