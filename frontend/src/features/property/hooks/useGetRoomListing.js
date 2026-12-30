import { useEffect, useState } from 'react'
import { loadRoomListing } from '../api/roomListings'

// Loads one room for the edit form. In add mode there is no room id, so nothing is loaded.
export default function useGetRoomListing(branchId, roomListingId) {
  const [roomListing, setRoomListing] = useState(null)
  const [loading, setLoading] = useState(Boolean(roomListingId))
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!roomListingId) return

    const controller = new AbortController()

    async function fetchRoomListing() {
      try {
        const result = await loadRoomListing(branchId, roomListingId, controller.signal)
        setRoomListing(result)
      } catch (err) {
        if (err.name === 'AbortError') return
        setError(err)
      } finally {
        if (!controller.signal.aborted) setLoading(false)
      }
    }

    fetchRoomListing()
    return () => controller.abort()
  }, [branchId, roomListingId])

  // Without a room id (add mode) always report "no room, not loading".
  return {
    roomListing: roomListingId ? roomListing : null,
    loading: roomListingId ? loading : false,
    error: roomListingId ? error : null,
  }
}
