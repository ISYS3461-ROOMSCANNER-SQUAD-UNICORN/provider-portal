import { useState, useEffect } from 'react'
// import loadBranches from "../api/branchService"

// TODO: DELETE after backend is on
let result = [{
    "id": "1",
    "name": "Test branch 1",
    "address": "123 Test Ave",
    "city": "Test City",
    "country": "US",
    "timezone": "America/Test",
}, {
    "id": "2",
    "name": "Test branch 2",
    "address": "321 Test Ave",
    "city": "Test City",
    "country": "US",
    "timezone": "America/Test",
}]

// TODO: DELETE after backend is on
// result = []

function useGetBranches()  {
    const [branches, setBranches] = useState([])

    async function fetchBranches() {
        // const result = await loadBranches()
        setBranches(result)
    }

    useEffect(() => {
        fetchBranches()
    }, [])

    return { branches, fetchBranches }
}

export default useGetBranches