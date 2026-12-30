import { useState } from 'react'
import { useNavigate } from 'react-router'
import { createRoomListing, updateRoomListing } from '../api/roomListings'
import useGetAmenities from './useGetAmenities'
import useGetDiscountPackages from './useGetDiscountPackages'
import useGetRoomListing from './useGetRoomListing'

// Empty form for "Add room". Everything is a string, because that is what inputs give us.
const EMPTY_ROOM = {
  name: '',
  bedType: '',
  pricePerNight: '', // typed in dollars
  quantity: '',
  capacity: '',
  description: '',
  amenityCodes: [],
  discountPackageId: '',
}

// Turns a saved room into form values (the database stores cents, the input shows dollars)
// GET .../rooms and .../rooms/{id} return RoomListingInternalSummary: "amenities" is a list of
// { code, label } objects, and the chosen discount package comes back as a
// "discount" object ({ id, name, percent }), not a discountPackageId string.
function toFormValues(roomListing) {
  return {
    name: roomListing.name,
    bedType: roomListing.bedType,
    pricePerNight: (roomListing.pricePerNight / 100).toFixed(2),
    quantity: String(roomListing.quantity),
    capacity: String(roomListing.capacity),
    description: roomListing.description ?? '',
    amenityCodes: roomListing.amenities?.map((amenity) => amenity.code) ?? [],
    discountPackageId: roomListing.discount?.id ?? '',
  }
}

// A whole number of at least 1 (used for quantity and max guests)
function isAtLeastOne(text) {
  return Number.isInteger(Number(text)) && Number(text) >= 1
}

// Messages shown under each field. Keep them the same as the backend's, so they read the same.
function validate(values) {
  const errors = {}
  if (!values.name.trim()) errors.name = 'Enter a room name. Customers see it in search.'
  if (!values.bedType) errors.bedType = 'Choose a room type.'
  if (!(Number(values.pricePerNight) >= 1)) errors.pricePerNight = 'Enter a price of at least $1.00.'
  if (!isAtLeastOne(values.quantity)) errors.quantity = 'Quantity must be at least 1.'
  if (!isAtLeastOne(values.capacity)) errors.capacity = 'Max guests must be at least 1.'
  return errors
}

// Basic error messages, matching the pattern used by useBranchForm
function errorMess(err) {
  if (err.status === 400) return err.message // the server's own validation message
  if (err.status >= 500) return 'Server error.'
  return 'Check your connection and try again.'
}

export default function useRoomListingForm(branchId, roomListingId) {
  const navigate = useNavigate()
  const isEdit = Boolean(roomListingId)

  // Data the form needs
  const { roomListing, loading: roomLoading, error: roomError } = useGetRoomListing(branchId, roomListingId)
  const { amenities, loading: amenityLoading, error: amenitiesError } = useGetAmenities()
  const { packages, loading: discountPackageLoading, error: packagesError } = useGetDiscountPackages()
  // One error/loading for the whole form
  const lookUpError = roomError ?? amenitiesError ?? packagesError
  const loading = roomLoading || amenityLoading || discountPackageLoading

  // Input field edits 
  const [inputEdits, setInputEdits] = useState({})
  const values = { ...(roomListing ? toFormValues(roomListing) : EMPTY_ROOM), ...inputEdits }

  // Photos picked on this page. They are not sent yet: the backend will process and store them later.
  const [photos, setPhotos] = useState([])

  // Form status
  const [submitted, setSubmitted] = useState(false)
  const [saving, setSaving] = useState(false)
  const [submitError, setSubmitError] = useState('')

  // Check input errors
  const errors = validate(values)
  const fieldErrorCount = Object.keys(errors).length
  // Only show errors after the user has tried to save
  const fieldErrors = submitted ? errors : {}

  function handleChange(e) {
    const { name, value } = e.target
    setInputEdits((current) => ({ ...current, [name]: value }))
  }

  // Click an amenity to turn it on, click again to turn it off
  function toggleAmenity(code) {
    const selected = values.amenityCodes
    const next = selected.includes(code) ? selected.filter((c) => c !== code) : [...selected, code]
    setInputEdits((current) => ({ ...current, amenityCodes: next }))
  }

  function addPhotos(files) {
    setPhotos((current) => [...current, ...Array.from(files)])
  }

  function removePhoto(index) {
    setPhotos((current) => current.filter((_, i) => i !== index))
  }

  async function handleSubmit(e) {
    e.preventDefault()

    if (saving) return // Prevent duplicate submission

    setSubmitted(true)
    setSubmitError('')

    if (fieldErrorCount > 0) return

    // The payload matches what the backend expects for a room
    const payload = {
      name: values.name.trim(),
      bedType: values.bedType,
      pricePerNight: Math.round(Number(values.pricePerNight) * 100), // dollars -> cents
      quantity: Number(values.quantity),
      capacity: Number(values.capacity),
      description: values.description.trim(),
      amenityCodes: values.amenityCodes,
      discountPackageId: values.discountPackageId || null, // empty means "None"
    }

    setSaving(true)
    try {
      if (isEdit) {
        await updateRoomListing(branchId, roomListingId, payload)
      } else {
        await createRoomListing(branchId, payload)
      }
      navigate(`/properties/${branchId}/rooms`, {
        state: { successMessage: `Room ${payload.name} saved.` },
      })
    } catch (err) {
      console.log(err)
      setSubmitError(errorMess(err))
    } finally {
      setSaving(false)
    }
  }

  return {
    values, fieldErrors, fieldErrorCount, submitted, submitError, saving, isEdit, loading, lookUpError,
    amenities, packages, photos,
    handleChange, toggleAmenity, addPhotos, removePhoto, handleSubmit,
  }
}