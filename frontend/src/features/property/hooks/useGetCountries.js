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

  async function fetchCountries() {
      try {
        const result = await getServiceCountries()
        setCountries(result)
      } catch (error) {
        console.error('Could not load countries', error)
      }
    }

  useEffect(() => {
    if (enabled) fetchCountries()
  }, [enabled])

  return { countries }
}
