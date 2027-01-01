import { Link } from 'react-router'
import { BedDouble, Plus } from 'lucide-react'
import { Alert } from './Alert'
import LoadingSkeleton from './LoadingSkeleton'
import { RoomTableRow } from './RoomTableRow'

export function RoomTable({ branchId, rooms, loading, error, retry, onArchive }) {
  if (loading) {
    return <LoadingSkeleton label="Loading rooms" />
  }

  if (error) {
    return (
      <Alert title="Couldn't load rooms for this branch.">
        Check your connection and try again.
        <button type="button" className="btn btn-sm" onClick={retry}>Try again</button>
      </Alert>
    )
  }

  if (rooms.length === 0) {
    return (
      <section className="card">
        <div className="empty">
          <span className="ico"><BedDouble aria-hidden="true" /></span>
          <h2>No rooms in this branch</h2>
          <p>Add a room with its price, quantity, photos and amenities. Customers can book it once it's saved.</p>
          <Link className="btn" to={`/properties/${branchId}/rooms/new`}><Plus aria-hidden="true" />Add room</Link>
        </div>
      </section>
    )
  }

  return (
    <section className="card table-wrap">
      <table className="table">
        <thead>
          <tr>
            <th>Room</th>
            <th className="r">Price / night</th>
            <th className="r">Quantity</th>
            <th>Amenities</th>
            <th>Discount</th>
            <th aria-label="Actions" />
          </tr>
        </thead>
        <tbody>
          {rooms.map((room) => (
            <RoomTableRow key={room.id} branchId={branchId} room={room} onArchive={onArchive} />
          ))}
        </tbody>
      </table>
    </section>
  )
}
