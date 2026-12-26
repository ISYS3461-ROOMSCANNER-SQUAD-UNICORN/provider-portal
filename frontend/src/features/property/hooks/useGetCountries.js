import { useEffect, useState } from 'react'
import { getServiceCountries } from "../api/countries"


// TODO: DELETE after backend is on
// let result = [{
//     "code": 'US', "name": 'USA'
// }, {
//     "code": 'CA', "name": 'Canada'
// }]

// Each country looks like: { code: 'US', name: 'USA' }
export default function useGetCountries(enabled = true) {
  const [countries, setCountries] = useState([])
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!enabled) return

    async function fetchCountries() {
      try {
        setCountries(await getServiceCountries())
      } catch (error) {
        console.error('Could not load countries', error)
        setError(error)
      }
    }

    fetchCountries()
  }, [enabled])

  return { 
    countries, 
    error 
  }
}
