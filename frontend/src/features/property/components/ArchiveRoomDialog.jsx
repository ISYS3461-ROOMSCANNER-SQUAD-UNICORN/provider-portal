const openDialog = (dialog) => {
  if (dialog && !dialog.open) dialog.showModal()
}

// Asks "are you sure?" before archiving. Shows nothing when there is no room to ask about.
export function ArchiveRoomDialog({ room, archiving, onCancel, onConfirm }) {
  if (!room) return null

  return (
    <dialog className="dialog" aria-labelledby="archive-title" ref={openDialog} onClose={onCancel}>
      <div className="dlg-body">
        <h2 id="archive-title">Archive {room.name}?</h2>
        <p className="muted">
          It stops showing in search and can't be booked. Past bookings keep their details. You can't undo this.
        </p>
      </div>
      <div className="dlg-foot">
        <button type="button" className="btn btn-ghost" onClick={onCancel} disabled={archiving}>Keep room</button>
        <button type="button" className="btn btn-danger-solid" onClick={onConfirm} disabled={archiving} aria-busy={archiving}>
          {archiving && <span className="spinner" aria-hidden="true" />}
          Archive room
        </button>
      </div>
    </dialog>
  )
}
