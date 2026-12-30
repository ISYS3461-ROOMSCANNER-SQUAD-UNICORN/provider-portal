import { useState } from 'react'
import { archiveRoomListing } from '../api/roomListings'

// The archive flow of the room list: ask, confirm, then show how it went.
// removeRoom comes from useGetRoomListings, so the list updates without a second fetch.
export default function useArchiveRoomListing(branchId, removeRoom) {
  const [target, setTarget] = useState(null) // the target room listing the dialog is asking about
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null) // { type: 'archived' | 'blocked' | 'failed', roomName }

  function askToArchive(room) {
    setResult(null)
    setTarget(room)
  }

  function cancel() {
    setTarget(null)
  }

  async function confirm() {
    setLoading(true)
    try {
      // Archive room request to backend
      await archiveRoomListing(branchId, target.id)
      // Remove room from roomListings list
      removeRoom(target.id)
      // For alert
      setResult({ type: 'archived', roomName: target.name })
    } catch (err) {
      // 409 = the room has upcoming bookings
      setResult({ type: err.status === 409 ? 'blocked' : 'failed', roomName: target.name })
    } finally {
      setLoading(false)
      setTarget(null)
    }
  }

  function clearResult() {
    setResult(null)
  }

  return { target, loading, result, askToArchive, cancel, confirm, clearResult }
}
