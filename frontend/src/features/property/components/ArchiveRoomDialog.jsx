import { Button } from './Button'

// Asks "are you sure?" before archiving. Shows nothing when there is no room to ask about.
export function ArchiveRoomDialog({ room, archiving, onCancel, onConfirm }) {
  if (!room) return null

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/40 p-4">
      <div className="w-full max-w-md rounded-xl bg-white p-6 shadow-xl">
        <h2>Archive {room.name}?</h2>
        <p className="text-gray-600">
          It stops showing in search and can't be booked. Past bookings keep their details. You can't undo this.
        </p>
        <div className="mt-6 flex justify-end gap-3">
          <Button type="button" variant="secondary" onClick={onCancel} disabled={archiving}>
            Keep room
          </Button>
          <Button type="button" variant="danger" onClick={onConfirm} disabled={archiving}>
            {archiving ? 'Archiving…' : 'Archive room'}
          </Button>
        </div>
      </div>
    </div>
  )
}
