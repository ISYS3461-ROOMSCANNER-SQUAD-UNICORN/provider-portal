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
      <section role="alert" className="rounded-xl bg-white p-6" data-state="error">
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
      <p className="py-12 text-center text-base text-gray-500" data-state="empty">
        No rooms in this branch yet. Add one above to get started!
      </p>
    )
  }

  return (
    <section className="overflow-x-auto rounded-xl bg-white" data-state="ready">
      <table className="w-full border-collapse text-left text-base text-gray-900">
        <thead>
          <tr className="border-b border-[#dfe6e6] text-[13px] font-medium text-gray-500">
            <th className="px-6 py-4">Room</th>
            <th className="px-6 py-4">Price / night</th>
            <th className="px-6 py-4">Quantity</th>
            <th className="px-6 py-4">Amenities</th>
            <th className="px-6 py-4">Discount</th>
            <th className="px-6 py-4">Actions</th>
          </tr>
        </thead>
        <tbody className="[&>tr]:border-b [&>tr]:border-[#dfe6e6] [&>tr:last-child]:border-b-0 [&>tr:hover]:bg-[#edf4f0] [&_td]:px-6 [&_td]:py-4 [&_td]:align-middle">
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