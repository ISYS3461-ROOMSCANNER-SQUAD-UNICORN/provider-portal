import { Link, useParams } from 'react-router'
import { Pencil, Plus } from 'lucide-react'
import '../property.css'
import { Alert } from '../components/Alert.jsx'
import { ArchiveRoomDialog } from '../components/ArchiveRoomDialog.jsx'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { Button } from '../components/Button.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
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
    <div className="pp-root pp:flex pp:flex-col pp:gap-6">
      <Breadcrumbs
        items={[
          { label: 'Properties', to: '/properties' },
          { label: branch?.name ?? 'Rooms' },
        ]}
      />

      <PageHeader
        title={branch?.name ?? 'Rooms'}
        description={branch?.address ? `${branch.address} · ${branch.timeZone}` : undefined}
        actions={
          <>
            <Button as={Link} to={`/properties/${branchId}/edit`} variant="secondary">
              <Pencil aria-hidden="true" />
              Edit branch
            </Button>
            <Button as={Link} to={`/properties/${branchId}/rooms/new`}
                    state={{ branchName: branch?.name, branchAddress: branch?.address }}>
              <Plus aria-hidden="true" />
              Add room
            </Button>
          </>
        }
      />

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
