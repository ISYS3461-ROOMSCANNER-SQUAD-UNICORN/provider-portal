import { Link } from 'react-router'
import { Button } from './Button'
import LoadingSkeleton from './LoadingSkeleton'
import { RoomTableRow } from './RoomTableRow'

export function RoomTable({ 
    branchId, branchName, branchAddress, 
    rooms, loading, error, retry, 
    onArchive 
}) {
  if (loading) {
    return <LoadingSkeleton />
  }

  if (error) {
    return (
      <section role="alert" className="rounded-xl bg-(--surface) p-6" data-state="error">
        <p className="mb-3">
          <strong>Couldn't load rooms for this branch.</strong> Check your connection and try again.
        </p>
        <Button type="button" variant="secondary" onClick={retry}>
          Try again
        </Button>
      </section>
    )
  }

  if (rooms.length === 0) {
    return (
      <section className="flex flex-col items-center gap-3 rounded-xl bg-(--surface) px-6 py-12 text-center" data-state="empty">
        <h2 className="mb-0">No rooms in this branch</h2>
        <p className="mb-0 max-w-md text-(--text-secondary)">
          Add a room with its price, quantity, photos and amenities. Customers can book it once it's saved.
        </p>
      </section>
    )
  }

  return (
    <section className="overflow-x-auto rounded-xl bg-(--surface)" data-state="ready">
      <table className="w-full border-collapse text-left text-base text-(--text)">
        <thead>
          <tr className="border-b border-(--separator) text-[13px] font-medium text-(--text-secondary)">
            <th className="px-6 py-4">Room</th>
            <th className="px-6 py-4">Price / night</th>
            <th className="px-6 py-4">Quantity</th>
            <th className="px-6 py-4">Amenities</th>
            <th className="px-6 py-4">Discount</th>
            <th className="px-6 py-4">Actions</th>
          </tr>
        </thead>
        
        <tbody className="[&>tr]:border-b [&>tr]:border-(--separator) [&>tr:last-child]:border-b-0 [&>tr:hover]:bg-(--fill) [&_td]:px-6 [&_td]:py-4 [&_td]:align-middle">
          {rooms.map((room) => (
            <RoomTableRow 
              key={room.id} 
              branchId={branchId} branchName={branchName} branchAddress={branchAddress} 
              room={room} onArchive={onArchive} 
            />
          ))}
        </tbody>
      </table>
    </section>
  )
}
