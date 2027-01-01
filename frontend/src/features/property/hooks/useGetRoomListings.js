import { useEffect, useState } from 'react'
import { loadRoomListings } from '../api/roomListings'

export default function useGetRoomListings(branchId) {
    const [roomListings, setRoomListings] = useState([])
    const [loading, setLoading] = useState(true)
    const [error, setError] = useState(null)
    const [reloadCount, setReloadCount] = useState(0)

    useEffect(() => {
        const controller = new AbortController()

        async function fetchRoomListings() {
            try {
                const result = await loadRoomListings(branchId, controller.signal)
                setRoomListings(result)
            } catch (err) {
                if (err.name === 'AbortError') return
                setError(err)
            } finally {
                if (!controller.signal.aborted) setLoading(false)
            }
        }

        fetchRoomListings()

        return () => controller.abort()
    }, [branchId, reloadCount])

    function retry() {
        setLoading(true)
        setError(null)
        setReloadCount((count) => count + 1)
    }

    // After archiving, drop the room from the list instead of loading everything again
    function removeRoom(roomId) {
        setRoomListings((current) => current.filter((room) => room.id !== roomId))
    }

    return { roomListings, loading, error, retry, removeRoom }
}
