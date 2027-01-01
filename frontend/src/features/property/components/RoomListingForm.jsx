import { Link, useParams } from 'react-router'
import {
  Accessibility, Bath, CookingPot, ImagePlus, Image as ImageIcon, PawPrint, Snowflake,
  Sparkles, WashingMachine, Wifi,
} from 'lucide-react'
import { Alert } from './Alert.jsx'
import { Button } from './Button.jsx'
import { FormField } from './FormField.jsx'
import LoadingSkeleton from './LoadingSkeleton.jsx'
import useRoomListingForm from '../hooks/useRoomListingForm'

const inputClass =
  'pp:h-11 pp:w-full pp:rounded-[10px] pp:border pp:border-line-strong pp:bg-card pp:px-3.5 pp:text-[16px] pp:text-text pp:outline-none ' +
  'pp:placeholder:text-text-3 pp:placeholder:opacity-80 ' +
  'pp:focus:border-accent pp:focus:ring-4 pp:focus:ring-accent/20 ' +
  'pp:aria-invalid:border-st-cancelled ' +
  // Not "read-only:" here: CSS counts every <select> as read-only, so it would grey out the dropdowns too.
  'pp:[&[readonly]]:bg-raised pp:[&[readonly]]:text-text-2 pp:disabled:bg-raised pp:disabled:text-text-2'

// Tinted-fill chip (mock's .chip): gray when off, pink when on
const CHIP = 'pp:inline-flex pp:h-8 pp:items-center pp:gap-1.5 pp:rounded-full pp:px-3.5 pp:text-[14px] pp:font-medium'
const CHIP_OFF = 'pp:bg-fill pp:text-text pp:hover:bg-fill-hover'
const CHIP_ON = 'pp:bg-accent-fill pp:text-on-fill pp:hover:bg-accent-fill-hover'

// The room types, as the backend stores them (room_listing.bed_type)
const BED_TYPES = [
  { value: 'BUNK_BED', label: 'Bunk' },
  { value: 'SINGLE_TWIN_BED', label: 'Single or twin' },
  { value: 'DOUBLE_BED', label: 'Double' },
]

// Labels match BED_TYPES above, for the "Customers see" preview
const BED_TYPE_LABELS = Object.fromEntries(BED_TYPES.map((type) => [type.value, type.label]))

// Icon per amenity code. Falls back to a generic icon for any amenity the backend adds later.
const AMENITY_ICONS = {
  FREE_WIFI: Wifi,
  KITCHEN: CookingPot,
  WASHING_MACHINE: WashingMachine,
  PETS_ALLOWED: PawPrint,
  PRIVATE_BATHROOM: Bath,
  AIR_CONDITIONING: Snowflake,
  DISABLED_FACILITIES: Accessibility,
}

function cent2dollar(cents) {
  return `$${(cents / 100).toFixed(2)}`
}

// One white borderless section with a title. Each part of the form is one Card (mock's .card + .card-head).
function Card({ title, children }) {
  return (
    <section className="pp:rounded-[12px] pp:bg-card">
      <h2 className="pp:px-8 pp:pb-2 pp:pt-6 pp:text-[20px] pp:font-semibold pp:tracking-[-0.022em] pp:text-text">{title}</h2>
      <div className="pp:flex pp:flex-col pp:gap-6 pp:px-8 pp:pb-8 pp:pt-4">{children}</div>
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
      <div className="pp:rounded-[12px] pp:bg-card pp:p-8">
        <p className="pp:mb-4 pp:text-text">
          <strong className="pp:font-semibold">{lookUpError.status === 404 ? lookUpError.message : "Couldn't load this form."}</strong>{' '}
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

  // Selected discount package (if any), used only by the "Customers see" preview below
  const selectedPackage = packages.find((pkg) => String(pkg.id) === String(values.discountPackageId))
  const priceCents = Math.round(Number(values.pricePerNight) * 100)
  const hasPrice = Number(values.pricePerNight) > 0
  const premiumCents = selectedPackage ? Math.round(priceCents * (1 - selectedPackage.percent / 100)) : priceCents

  return (
    <form noValidate onSubmit={handleSubmit} className="pp:grid pp:grid-cols-1 pp:items-start pp:gap-6 pp:lg:grid-cols-3">
      <div className="pp:flex pp:flex-col pp:gap-6 pp:lg:col-span-2">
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

          <div className="pp:grid pp:grid-cols-1 pp:gap-6 pp:md:grid-cols-2">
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

          <div className="pp:grid pp:grid-cols-1 pp:gap-6 pp:md:grid-cols-2">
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
              className={`${inputClass} pp:h-auto pp:min-h-24 pp:py-2.5`}
              placeholder="View, bed size, what's in the room"
              value={values.description}
              onChange={handleChange}
            />
          </FormField>
        </Card>

        {/* Input: Room photos */}
        <Card title="Photos">
          <label className="pp:flex pp:cursor-pointer pp:flex-col pp:items-center pp:gap-2 pp:rounded-[12px] pp:border-[1.5px] pp:border-dashed pp:border-line-strong pp:bg-raised pp:px-6 pp:py-8 pp:text-center pp:text-[14px] pp:text-text-2 pp:hover:border-accent">
            <ImagePlus className="pp:size-6 pp:text-text-3" aria-hidden="true" />
            <span className="pp:text-[16px] pp:font-medium pp:text-text">Choose photos</span>
            <span>JPG, PNG or WebP. The first photo is the cover.</span>
            <input
              type="file"
              accept="image/jpeg,image/png,image/webp"
              multiple
              hidden
              onChange={(e) => addPhotos(e.target.files)}
            />
          </label>

          {photos.length > 0 && (
            <ul className="pp:m-0 pp:flex pp:list-none pp:flex-wrap pp:gap-3 pp:p-0">
              {photos.map((photo, index) => (
                <li key={index} className="pp:flex pp:w-[112px] pp:flex-col pp:items-start pp:gap-1.5">
                  <span className="pp:flex pp:h-20 pp:w-28 pp:items-center pp:justify-center pp:rounded-[8px] pp:bg-raised pp:text-text-3">
                    <ImageIcon className="pp:size-5" aria-hidden="true" />
                  </span>
                  {index === 0 ? (
                    <span className="pp:inline-flex pp:h-[26px] pp:items-center pp:rounded-[6px] pp:bg-accent-tint pp:px-2.5 pp:text-[13px] pp:font-medium pp:text-accent-strong">Cover</span>
                  ) : (
                    <span className="pp:max-w-full pp:truncate pp:text-[13px] pp:text-text-2" title={photo.name}>
                      {photo.name}
                    </span>
                  )}
                  <button
                    type="button"
                    onClick={() => removePhoto(index)}
                    className="pp:text-[13px] pp:font-medium pp:text-accent-text pp:hover:underline"
                  >
                    Remove
                  </button>
                </li>
              ))}
            </ul>
          )}
        </Card>

        {/* Input: Amenities */}
        <Card title="Amenities">
          <div className="pp:flex pp:flex-wrap pp:gap-2">
            {amenities.map((amenity) => {
              const on = values.amenityCodes.includes(amenity.code)
              const AmenityIcon = AMENITY_ICONS[amenity.code] ?? Sparkles
              return (
                <button
                  key={amenity.code}
                  type="button"
                  onClick={() => toggleAmenity(amenity.code)}
                  aria-pressed={on}
                  className={`${CHIP} ${on ? CHIP_ON : CHIP_OFF}`}
                >
                  <AmenityIcon className="pp:size-4" aria-hidden="true" />
                  {amenity.label}
                </button>
              )
            })}
          </div>
        </Card>

        {/* Input: Discount package */}
        <Card title="Discount">
          <FormField id="discountPackageId" label="Discount package" hint="Only Premium customers get the discount. One package per room.">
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
        <div className="pp:flex pp:items-center pp:justify-end pp:gap-2">
          <Button as={Link} to={`/properties/${branchId}/rooms`} variant="ghost">
            Cancel
          </Button>
          <Button type="submit" disabled={saving}>
            {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save room'}
          </Button>
        </div>
      </div>

      {/* Aside: live preview, matching the mock's "Customers see" card */}
      <aside className="pp:rounded-[12px] pp:bg-card">
        <h2 className="pp:px-8 pp:pb-2 pp:pt-6 pp:text-[20px] pp:font-semibold pp:tracking-[-0.022em] pp:text-text">Customers see</h2>
        <div className="pp:flex pp:flex-col pp:gap-3 pp:px-8 pp:pb-8 pp:pt-4">
          <span className="pp:flex pp:h-36 pp:w-full pp:items-center pp:justify-center pp:rounded-[10px] pp:bg-raised pp:text-text-3">
            <ImageIcon className="pp:size-6" aria-hidden="true" />
          </span>
          <div>
            <strong className={values.name ? 'pp:text-text' : 'pp:text-text-3'}>
              {values.name || 'Room name'}
            </strong>
            <div className="pp:text-[14px] pp:text-text-2">
              {values.bedType ? BED_TYPE_LABELS[values.bedType] : 'Room type'}
              {values.capacity ? ` · up to ${values.capacity} guests` : ''}
            </div>
          </div>
          {hasPrice && (
            <>
              <hr className="pp:my-1 pp:border-0 pp:border-t pp:border-line" />
              <dl className="pp:flex pp:flex-col pp:gap-2 pp:text-[14px]">
                <div className="pp:flex pp:items-center pp:justify-between">
                  <dt className="pp:text-text-2">Everyone</dt>
                  <dd className="pp:font-medium pp:text-text">{cent2dollar(priceCents)} / night</dd>
                </div>
                <div className="pp:flex pp:items-center pp:justify-between">
                  <dt className="pp:text-text-2">Premium customers</dt>
                  <dd className="pp:font-semibold pp:text-text">{cent2dollar(premiumCents)} / night</dd>
                </div>
              </dl>
            </>
          )}
        </div>
      </aside>
    </form>
  )
}
