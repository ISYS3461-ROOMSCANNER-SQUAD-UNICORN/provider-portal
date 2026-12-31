import { Link, useParams } from 'react-router'
import { Alert } from './Alert.jsx'
import { Button } from './Button.jsx'
import { FormField } from './FormField.jsx'
import LoadingSkeleton from './LoadingSkeleton.jsx'
import useRoomListingForm from '../hooks/useRoomListingForm'

const inputClass =
  'h-11 w-full rounded-[10px] border border-gray-300 bg-white px-3 text-base outline-none ' +
  'focus:border-[#235e55] focus:ring-2 focus:ring-[#235e55]/20 ' +
  'aria-invalid:border-red-600 ' +
  // Not "read-only:" here: CSS counts every <select> as read-only, so it would grey out the dropdowns too.
  '[&[readonly]]:bg-gray-100 [&[readonly]]:text-gray-500 disabled:bg-gray-100 disabled:text-gray-500'

// The room types, as the backend stores them (room_listing.bed_type)
const BED_TYPES = [
  { value: 'BUNK_BED', label: 'Bunk' },
  { value: 'SINGLE_TWIN_BED', label: 'Single or twin' },
  { value: 'DOUBLE_BED', label: 'Double' },
]

// One white box with a title. Each part of the form is one Card.
function Card({ title, children }) {
  return (
    <section className="rounded-xl border border-[#dfe6e6] bg-white">
      <h2 className="m-0 border-b border-[#dfe6e6] px-6 py-4">{title}</h2>
      <div className="flex flex-col gap-6 p-6">{children}</div>
    </section>
  )
}

export function RoomListingForm() {
  const { branchId, roomListingId } = useParams()
  const {
    values, fieldErrors, fieldErrorCount, submitted, submitError, saving, isEdit, loading, lookUpError,
    amenities, packages, photos,
    handleChange, toggleAmenity, addPhotos, removePhoto, handleSubmit,
  } = useRoomListingForm(branchId, roomListingId)

  // Edit mode: wait for the room before showing the form
  if (loading) {
    return <LoadingSkeleton />
  }

  // Look up errors: cannot fetch data from backend
  if (lookUpError) {
    return (
      <div className="rounded-xl border border-[#dfe6e6] bg-white p-8">
        <p className="mb-4">
          <strong>{lookUpError.status === 404 ? lookUpError.message : "Couldn't load this form."}</strong>{' '}
          <br />
          {lookUpError.status === 404
            ? 'It may have been archived, or the link is wrong.'
            : 'Check your connection and try again.'}
        </p>
        <Button as={Link} to={`/properties/${branchId}/rooms`} variant="secondary">
          Back to listings
        </Button>
      </div>
    )
  }

  return (
    <form noValidate onSubmit={handleSubmit} className="flex flex-col gap-6">
      {/* Error alert: Input field check alert */}
      {submitted && fieldErrorCount > 0 && (
        <Alert title={fieldErrorCount === 1 ? '1 field needs fixing.' : `${fieldErrorCount} fields need fixing.`}>
          Nothing was saved.
        </Alert>
      )}
      {/* Error alert: Server could not save */}
      {submitError && <Alert title="Couldn't save the room.">{submitError} Nothing was saved.</Alert>}

      <Card title="Details">
        {/* Input: Room name */}
        <FormField id="name" label="Room name" required error={fieldErrors.name}>
          <input
            id="name"
            name="name"
            className={inputClass}
            placeholder="e.g. Deluxe King"
            value={values.name}
            onChange={handleChange}
            aria-invalid={Boolean(fieldErrors.name)}
          />
        </FormField>

        <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
          {/* Input: Bed type */}
          <FormField id="bedType" label="Bed type" required error={fieldErrors.bedType}>
            <select
              id="bedType"
              name="bedType"
              className={inputClass}
              value={values.bedType}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.bedType)}
            >
              <option value="">Choose a type</option>
              {BED_TYPES.map((type) => (
                <option key={type.value} value={type.value}>
                  {type.label}
                </option>
              ))}
            </select>
          </FormField>

          {/* Input: Price per night */}
          <FormField
            id="pricePerNight"
            label="Price per night (USD)"
            required
            hint="Full price. Discounts apply on top."
            error={fieldErrors.pricePerNight}
          >
            <input
              id="pricePerNight"
              name="pricePerNight"
              type="number"
              min="1"
              step="0.01"
              className={inputClass}
              placeholder="0.00"
              value={values.pricePerNight}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.pricePerNight)}
            />
          </FormField>
        </div>

        <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
          {/* Input: Room quantity */}
          <FormField id="quantity" label="Quantity" required hint="Rooms of this kind" error={fieldErrors.quantity}>
            <input
              id="quantity"
              name="quantity"
              type="number"
              min="1"
              className={inputClass}
              value={values.quantity}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.quantity)}
            />
          </FormField>
          
          {/* Input: Capacity */}
          <FormField
            id="capacity"
            label="Max guests"
            required
            hint="Adults and children together"
            error={fieldErrors.capacity}
          >
            <input
              id="capacity"
              name="capacity"
              type="number"
              min="1"
              className={inputClass}
              value={values.capacity}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.capacity)}
            />
          </FormField>
        </div>

        <FormField id="description" label="Description" hint="Optional. Shown to customers.">
          <textarea
            id="description"
            name="description"
            className="min-h-28 w-full rounded-[10px] border border-gray-300 bg-white px-3 py-2 text-base outline-none focus:border-[#235e55] focus:ring-2 focus:ring-[#235e55]/20"
            placeholder="View, bed size, what's in the room"
            value={values.description}
            onChange={handleChange}
          />
        </FormField>
      </Card>
      
      {/* Input: Room photos */}
      <Card title="Photos (WIP)">
        <label className="flex cursor-pointer flex-col items-center gap-2 rounded-[10px] border-2 border-dashed border-gray-300 px-4 py-8 text-center">
          <span>Choose photos</span>
          <span className="text-sm text-gray-500">JPG, PNG or WebP. The first photo is the cover.</span>
          <input
            type="file"
            accept="image/jpeg,image/png,image/webp"
            multiple
            hidden
            onChange={(e) => addPhotos(e.target.files)}
          />
        </label>

        {photos.length > 0 && (
          <ul className="m-0 flex list-none flex-col gap-2 p-0">
            {photos.map((photo, index) => (
              <li key={index} className="flex items-center justify-between gap-4 text-sm">
                <span>
                  {index === 0 && <strong>Cover: </strong>}
                  {photo.name}
                </span>
                <button type="button" onClick={() => removePhoto(index)} className="text-gray-600 hover:text-red-700">
                  Remove
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>
      
      {/* Input: Amenities */}
      <Card title="Amenities">
        <div className="flex flex-wrap gap-2">
          {amenities.map((amenity) => {
            const on = values.amenityCodes.includes(amenity.code)
            return (
              <button
                key={amenity.code}
                type="button"
                onClick={() => toggleAmenity(amenity.code)}
                className={
                  'rounded-full border px-4 py-1.5 text-sm font-medium ' +
                  (on ? 'border-[#235e55] bg-[#235e55] text-white' : 'border-gray-300 bg-white text-gray-700')
                }
              >
                {amenity.label}
              </button>
            )
          })}
        </div>
      </Card>
      
      {/* Input: Discount package */}
      <Card title="Discount (WIP)">
        <FormField id="discountPackageId" label="Discount package" hint="Only Premium customers get the discount.">
          <select
            id="discountPackageId"
            name="discountPackageId"
            className={inputClass}
            value={values.discountPackageId}
            onChange={handleChange}
          >
            <option value="">None</option>
            {packages.map((pkg) => (
              <option key={pkg.id} value={pkg.id}>
                {pkg.name} · {pkg.percent}% off
              </option>
            ))}
          </select>
        </FormField>
      </Card>

      {/* Buttons */}
      <div className="flex items-center justify-end gap-3">
        <Button as={Link} to={`/properties/${branchId}/rooms`} variant="secondary">
          Cancel
        </Button>
        <Button type="submit" disabled={saving}>
          {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save room'}
        </Button>
      </div>
    </form>
  )
}