import { Button } from './Button'

// Asks "are you sure?" before archiving. Shows nothing when there is no room to ask about.
export function ArchiveRoomDialog({ room, archiving, onCancel, onConfirm }) {
  if (!room) return null

  return (
    <div className="pp:fixed pp:inset-0 pp:z-50 pp:flex pp:items-center pp:justify-center pp:bg-scrim pp:p-4 pp:backdrop-blur-[2px]">
      <div className="pp:w-full pp:max-w-[440px] pp:rounded-[16px] pp:bg-card pp:p-6 pp:shadow-float">
        <h2 className="pp:text-[20px] pp:font-semibold pp:text-text">Archive {room.name}?</h2>
        <p className="pp:mt-2 pp:text-text-2">
          It stops showing in search and can't be booked. Past bookings keep their details. You can't undo this.
        </p>
        <div className="pp:mt-6 pp:flex pp:justify-end pp:gap-2">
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
