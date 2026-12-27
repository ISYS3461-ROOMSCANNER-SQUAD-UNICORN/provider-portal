import { request } from '../../../shared/api/client.js'

// TODO: Flip to false after backend is on
const USE_MOCK = true
const MOCK_BRANCHES = [{
  "id": "1",
  "name": "Test branch 1",
  "address": "123 Test Ave",
  "cityName": "Test City",
  "countryName": "United States",
  "countryCode": "US",
  "timeZone": "America/Test",
}, {
  "id": "2",
  "name": "Test branch 2",
  "address": "321 Test Ave",
  "cityName": "Test City",
  "countryName": "United States",
  "countryCode": "US",
  "timeZone": "America/Test",
}]

// Get all branches of the provider
export function loadBranches(signal) {
  if (USE_MOCK) {
    return Promise.resolve(MOCK_BRANCHES)
  }

  return request('/properties/branches', { signal })
}

// Get branch info based on branchId
export function loadBranch(branchId, signal) {
  if (USE_MOCK) {
    const branch = MOCK_BRANCHES.find(
      (branch) => branch.id === branchId
    )

    return Promise.resolve(branch ?? null)
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}`,
    { signal }
  )
}

// Add a new branch
export function createBranch({ name, address, cityId }) {
  return request(`/properties/branches`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, address, cityId }),
  })
}

// Update a new branch
export function updateBranch(branchId, { name, address, cityId }) {
  return request(`/properties/branches/${branchId}`, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ name, address, cityId }),
  })
}

