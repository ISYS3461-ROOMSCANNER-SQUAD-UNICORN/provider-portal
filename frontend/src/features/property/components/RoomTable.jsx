import { Button } from './Button'
import LoadingSkeleton from './LoadingSkeleton'
import { RoomTableRow } from './RoomTableRow'

// Table rows are borderless inside a white section, with inset separators (mock's .table)
const TABLE_BODY =
  'pp:[&>tr+tr>td]:border-t pp:[&>tr+tr>td]:border-line ' +
  'pp:[&>tr:hover>td]:bg-raised pp:[&_td]:px-5 pp:[&_td]:py-5 pp:[&_td]:align-middle ' +
  'pp:[&>tr>td:first-child]:pl-8 pp:[&>tr>td:last-child]:pr-8'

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
      <section role="alert" className="pp:rounded-[12px] pp:bg-card pp:p-6" data-state="error">
        <p className="pp:mb-3 pp:text-text">
          <strong className="pp:font-semibold">Couldn't load rooms for this branch.</strong> Check your connection and try again.
        </p>
        <Button type="button" variant="secondary" onClick={retry}>
          Try again
        </Button>
      </section>
    )
  }

  if (rooms.length === 0) {
    return (
      <section className="pp:rounded-[12px] pp:bg-card pp:py-16 pp:text-center" data-state="empty">
        <p className="pp:text-[16px] pp:text-text-2">No rooms in this branch yet. Add one above to get started!</p>
      </section>
    )
  }

  return (
    <section className="pp:overflow-x-auto pp:rounded-[12px] pp:bg-card" data-state="ready">
      <table className="pp:w-full pp:border-collapse pp:text-left pp:text-[16px] pp:text-text pp:[font-variant-numeric:tabular-nums]">
        <thead className="pp:text-[13px] pp:font-medium pp:text-text-2">
          <tr>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:pl-8 pp:font-medium">Room</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:text-right pp:font-medium">Price / night</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:text-right pp:font-medium">Quantity</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:font-medium">Amenities</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:font-medium">Discount</th>
            <th className="pp:px-5 pp:pb-3 pp:pt-6 pp:pr-8 pp:text-right pp:font-medium">Actions</th>
          </tr>
        </thead>
        <tbody className={TABLE_BODY}>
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
