import { request } from '../../../shared/api/client.js'

// TODO: Flip to false after backend is on
const USE_MOCK = true

const MOCK_DISCOUNT_PACKAGES = []

// Discount packages that can be chosen for a room (only active ones)
export function loadDiscountPackages(signal) {
  if (USE_MOCK) {
    return Promise.resolve(MOCK_DISCOUNT_PACKAGES)
  }

  return request('/discounts?status=ACTIVE', { signal })
}