import { request } from '../../../shared/api/client.js'


// Get all branches of the provider
export function loadBranches(signal) {
  return request(`/properties/branches`, { signal })
}

// Get a branch info based on branchId
export function loadBranch(branchId, signal) {
  return request(`/properties/branches/${branchId}`, { signal })
}

