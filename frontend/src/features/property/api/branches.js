import { request } from '../../../shared/api/client.js'


// Get all branches of the provider
export function loadBranches(signal) {
  return request(`/properties/branches`, { signal })
}

// Get a branch info based on branchId
export function loadBranch(branchId, signal) {
  return request(`/properties/branches/${branchId}`, { signal })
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

