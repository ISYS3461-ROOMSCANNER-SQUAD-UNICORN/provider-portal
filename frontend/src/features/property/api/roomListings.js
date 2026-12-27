
import { request } from '../../../shared/api/client.js'

// TODO: Flip to false after backend is on
const USE_MOCK = true

const MOCK_LISTINGS = [
  {
    id: 'room-1',
    name: 'Deluxe King',
    bedType: 'DOUBLE_BED',
    capacity: 3,
    pricePerNight: 12000,
    quantity: 8,
    description: 'King bed, city view over 44th Street.',
    amenityCodes: ['FREE_WIFI'],
    discountPackageId: 'pkg-premium',
    photoCount: 5,
  },
  {
    id: 'room-2',
    name: 'Twin Room',
    bedType: 'SINGLE_TWIN_BED',
    capacity: 2,
    pricePerNight: 12000,
    quantity: 6,
    description: '',
    amenityCodes: ['FREE_WIFI', 'KITCHEN'],
    discountPackageId: null,
    photoCount: 4,
  },
  {
    id: 'room-3',
    name: 'Studio with Kitchen',
    bedType: 'DOUBLE_BED',
    capacity: 4,
    pricePerNight: 16500,
    quantity: 4,
    description: '',
    amenityCodes: ['KITCHEN', 'WASHING_MACHINE'],
    discountPackageId: 'pkg-winter',
    photoCount: 6,
  },
  {
    id: 'room-4',
    name: 'Budget Bunk',
    bedType: 'BUNK_BED',
    capacity: 1,
    pricePerNight: 4500,
    quantity: 12,
    description: '',
    amenityCodes: ['FREE_WIFI', 'KITCHEN', 'WASHING_MACHINE'],
    discountPackageId: null,
    photoCount: 0,
  },
]

// Every call sends JSON.
function jsonBody(method, body) {
  return {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  }
}

// All rooms of one branch
export function loadRoomListings(branchId, signal) {
  if (USE_MOCK) {
    return Promise.resolve(MOCK_LISTINGS)
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}/rooms`,
    { signal }
  )
}

// One room, used by the edit form
export function loadRoomListing(branchId, roomListingId, signal) {
  if (USE_MOCK) {
    const listing = MOCK_LISTINGS.find(
      (room) => room.id === roomListingId
    )

    return Promise.resolve(listing ?? null)
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}/rooms/${encodeURIComponent(roomListingId)}`,
    { signal }
  )
}

// Add a new room to a branch
export function createRoomListing(branchId, payload) {
  if (USE_MOCK) {
    const newListing = {
      ...payload,
      id: `room-${Date.now()}`,
    }

    MOCK_LISTINGS.push(newListing)

    return Promise.resolve(newListing)
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}/rooms`,
    jsonBody('POST', payload)
  )
}

// Save changes to an existing room
export function updateRoomListing(branchId, roomListingId, payload) {
  if (USE_MOCK) {
    const index = MOCK_LISTINGS.findIndex(
      (room) => room.id === roomListingId
    )

    if (index === -1) {
      return Promise.resolve(null)
    }

    MOCK_LISTINGS[index] = {
      ...MOCK_LISTINGS[index],
      ...payload,
    }

    return Promise.resolve(MOCK_LISTINGS[index])
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}/rooms/${encodeURIComponent(roomListingId)}`,
    jsonBody('PUT', payload)
  )
}

// Archive a room
export function archiveRoomListing(branchId, roomListingId) {
  if (USE_MOCK) {
    const index = MOCK_LISTINGS.findIndex(
      (room) => room.id === roomListingId
    )

    if (index === -1) {
      return Promise.resolve(null)
    }

    const [archived] = MOCK_LISTINGS.splice(index, 1)

    return Promise.resolve(archived)
  }

  return request(
    `/properties/branches/${encodeURIComponent(branchId)}/rooms/${encodeURIComponent(roomListingId)}/archive`,
    { method: 'POST' }
  )
}
