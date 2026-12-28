import { useEffect, useState } from 'react'
import { getRatingComments } from '../api/ratings.js'

const loading = { status: 'loading', comments: [], nextCursor: null, error: null }

export function useRatingComments() {
  const [state, setState] = useState(loading)
  // CP only gives the next cursor, so remember the earlier ones to go back. The first page has none.
  const [cursors, setCursors] = useState([null])
  useEffect(() => {
    const controller = new AbortController()
    getRatingComments(cursors.at(-1), controller.signal)
      .then(({ comments, nextCursor }) => {
        if (!controller.signal.aborted) setState({ status: 'ready', comments, nextCursor, error: null })
      })
      .catch((error) => {
        if (!controller.signal.aborted) setState({ ...loading, status: 'error', error })
      })
    return () => controller.abort()
  }, [cursors])

  function open(nextCursors) {
    setState(loading)
    setCursors(nextCursors)
  }
  return {
    ...state,
    page: cursors.length,
    showNext: () => open([...cursors, state.nextCursor]),
    showPrevious: () => open(cursors.slice(0, -1)),
    retry: () => open([...cursors]),
  }
}
