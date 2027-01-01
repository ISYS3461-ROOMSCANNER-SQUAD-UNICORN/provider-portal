import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'

// A form passes the name of what it saved to the list page (location state), for the "saved" message.
export default function useSavedName() {
  const { pathname, state } = useLocation()
  const navigate = useNavigate()
  const [savedName] = useState(state?.savedName)

  // Clear it from the location, so refreshing the page doesn't show the message again
  useEffect(() => {
    if (state?.savedName) navigate(pathname, { replace: true, state: null })
  }, [pathname, state, navigate])

  return savedName
}
