import { Link, useParams } from 'react-router'
import { Pencil, Plus } from 'lucide-react'
import '../property.css'
import { Alert } from '../components/Alert.jsx'
import { ArchiveRoomDialog } from '../components/ArchiveRoomDialog.jsx'
import { Breadcrumbs } from '../components/Breadcrumbs.jsx'
import { PageHeader } from '../components/PageHeader.jsx'
import { RoomTable } from '../components/RoomTable.jsx'
import useArchiveRoomListing from '../hooks/useArchiveRoomListing'
import useGetBranch from '../hooks/useGetBranch'
import useGetRoomListings from '../hooks/useGetRoomListings'
import useSavedName from '../hooks/useSavedName'

export default function RoomListingPage() {
  // Owning branch's info
  const { branchId } = useParams()
  const { branch } = useGetBranch(branchId)

  // Get room listings
  const { roomListings, loading, error, retry, removeRoom } = useGetRoomListings(branchId)

  const savedName = useSavedName()

  // Room listing archiving
  const archive = useArchiveRoomListing(branchId, removeRoom)
  const roomArchiveResult = archive.result // Result from archiving a room

  return (
    <div className="property-page">
      <Breadcrumbs
        items={[
          { label: 'Properties', to: '/properties' },
          { label: branch?.name ?? 'Rooms' },
        ]}
      />

      <PageHeader
        title={branch?.name ?? 'Rooms'}
        description={branch && `${branch.address} · ${branch.timeZone}`}
        actions={
          <>
            <Link className="btn" to={`/properties/${branchId}/edit`}><Pencil aria-hidden="true" />Edit branch</Link>
            <Link className="btn btn-primary" to={`/properties/${branchId}/rooms/new`}><Plus aria-hidden="true" />Add room</Link>
          </>
        }
      />

      {savedName && <Alert variant="success" title={`${savedName} saved.`}>Customers see the changes now.</Alert>}

      {/* Archive result message */}
      {roomArchiveResult?.type === 'archived' && (
        <Alert variant="success" title={`${roomArchiveResult.roomName} archived.`}>
          It no longer shows in search. Past bookings still show it.
        </Alert>
      )}
      {roomArchiveResult?.type === 'blocked' && (
        <Alert title={`Couldn't archive ${roomArchiveResult.roomName}.`}>
          This room has upcoming bookings. Cancel or finish them first.
          <Link className="btn btn-sm" to="/bookings">View bookings</Link>
        </Alert>
      )}
      {roomArchiveResult?.type === 'failed' && (
        <Alert title={`Couldn't archive ${roomArchiveResult.roomName}.`}>Check your connection and try again.</Alert>
      )}

      {/* Table: rooms */}
      <RoomTable
        branchId={branchId}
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
