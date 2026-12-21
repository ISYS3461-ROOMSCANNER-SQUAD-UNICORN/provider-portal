import { request } from '../../../shared/api/client.js'

// TODO: remove this and the providerId params once auth is in. The backend will
// then take the provider from the login instead of the request.
// Use the same id you put in the branch.provider_id column of your test rows.
const MOCK_PROVIDER_ID = '11111111-1111-1111-1111-111111111111'

export function loadBranches(signal) {
  return request(`/properties/branches?providerId=${MOCK_PROVIDER_ID}`, { signal })
}

export function loadBranch(branchId, signal) {
  return request(`/properties/branches/${branchId}?providerId=${MOCK_PROVIDER_ID}`, { signal })
}

