import { Link, useParams } from 'react-router'
import {
  Accessibility, Bath, CookingPot, Image, ImagePlus, PawPrint, Snowflake, Sparkles, WashingMachine, Wifi,
} from 'lucide-react'
import { Alert } from './Alert.jsx'
import { FormField } from './FormField.jsx'
import LoadingSkeleton from './LoadingSkeleton.jsx'
import useRoomListingForm from '../hooks/useRoomListingForm'

// The room types, as the backend stores them (room_listing.bed_type)
const BED_TYPES = [
  { value: 'BUNK_BED', label: 'Bunk' },
  { value: 'SINGLE_TWIN_BED', label: 'Single or twin' },
  { value: 'DOUBLE_BED', label: 'Double' },
]

// Labels match BED_TYPES above, for the "Customers see" preview
const BED_TYPE_LABELS = Object.fromEntries(BED_TYPES.map((type) => [type.value, type.label]))

// Icon per amenity code, in the order the form shows them.
// Falls back to a generic icon for any amenity the backend adds later.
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

const AMENITY_ORDER = Object.keys(AMENITY_ICONS)

export function RoomListingForm({ saved }) {
  const { branchId, roomListingId } = useParams()
  const {
    values, fieldErrors, fieldErrorCount, submitCount, submitError, saving, isEdit, loading, lookUpError,
    amenities, packages, canChooseDiscount,
    handleChange, toggleAmenity, handleSubmit,
  } = useRoomListingForm(branchId, roomListingId, saved)
  const roomsPath = `/properties/${branchId}/rooms`

  // Edit mode: wait for the room before showing the form
  if (loading) {
    return <LoadingSkeleton label="Loading room form" />
  }

  // Look up errors: cannot fetch data from backend
  if (lookUpError) {
    const missing = lookUpError.status === 404
    return (
      <Alert title={missing ? lookUpError.message : "Couldn't load this form."}>
        {missing ? 'It may have been archived, or the link is wrong.' : 'Check your connection and try again.'}
        <Link className="btn btn-sm" to={roomsPath}>Back to rooms</Link>
      </Alert>
    )
  }

  const sortedAmenities = [...amenities].sort((a, b) => AMENITY_ORDER.indexOf(a.code) - AMENITY_ORDER.indexOf(b.code))

  // Selected discount package (if any), used only by the "Customers see" preview below
  const selectedPackage = packages.find((pkg) => String(pkg.id) === String(values.discountPackageId))
  const priceCents = Math.round(Number(values.pricePerNight) * 100)
  const hasPrice = Number(values.pricePerNight) > 0
  const premiumCents = selectedPackage ? Math.round(priceCents * (1 - selectedPackage.percent / 100)) : priceCents
  const guests = Number(values.capacity)
  const previewDetails = BED_TYPE_LABELS[values.bedType] +
    (guests > 0 ? ` · up to ${guests} ${guests === 1 ? 'guest' : 'guests'}` : '')

  return (
    <>
      {/* Error alert: Input field check alert. The key shows it again each time Save is pressed. */}
      {submitCount > 0 && fieldErrorCount > 0 && (
        <Alert key={submitCount} focus title={fieldErrorCount === 1 ? '1 field needs fixing.' : `${fieldErrorCount} fields need fixing.`}>
          Nothing was saved.
        </Alert>
      )}
      {/* Error alert: Server could not save */}
      {submitError && <Alert focus title="Couldn't save the room.">{submitError} Nothing was saved.</Alert>}

      <form className="split" noValidate onSubmit={handleSubmit}>
        <div className="stack">
          <section className="card">
            <div className="card-head"><h2>Details</h2></div>
            <div className="card-body form">
              {/* Input: Room name */}
              <FormField id="name" label="Room name" required error={fieldErrors.name}>
                <input
                  className="input" id="name" name="name" placeholder="e.g. Deluxe King"
                  value={values.name} onChange={handleChange}
                  aria-invalid={Boolean(fieldErrors.name)} aria-describedby={fieldErrors.name && 'name-err'}
                />
              </FormField>

              <div className="grid-2">
                {/* Input: Room type (the backend calls it bedType) */}
                <FormField id="bedType" label="Room type" required error={fieldErrors.bedType}>
                  <select
                    className="select" id="bedType" name="bedType"
                    value={values.bedType} onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.bedType)} aria-describedby={fieldErrors.bedType && 'bedType-err'}
                  >
                    <option value="">Choose a type</option>
                    {BED_TYPES.map((type) => <option key={type.value} value={type.value}>{type.label}</option>)}
                  </select>
                </FormField>

                {/* Input: Price per night */}
                <FormField
                  id="pricePerNight" label="Price per night (USD)" required
                  hint="Full price. Discounts apply on top." error={fieldErrors.pricePerNight}
                >
                  <input
                    className="input num" id="pricePerNight" name="pricePerNight"
                    type="number" min="1" step="0.01" placeholder="0.00"
                    value={values.pricePerNight} onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.pricePerNight)} aria-describedby={fieldErrors.pricePerNight && 'pricePerNight-err'}
                  />
                </FormField>
              </div>

              <div className="grid-2">
                {/* Input: Room quantity */}
                <FormField id="quantity" label="Quantity" required hint="Rooms of this kind" error={fieldErrors.quantity}>
                  <input
                    className="input num" id="quantity" name="quantity" type="number" min="1"
                    value={values.quantity} onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.quantity)} aria-describedby={fieldErrors.quantity && 'quantity-err'}
                  />
                </FormField>

                {/* Input: Capacity. The mock asks for adults and children apart, but we store one number (D11). */}
                <FormField id="capacity" label="Max guests" required hint="Adults and children together" error={fieldErrors.capacity}>
                  <input
                    className="input num" id="capacity" name="capacity" type="number" min="1"
                    value={values.capacity} onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.capacity)} aria-describedby={fieldErrors.capacity && 'capacity-err'}
                  />
                </FormField>
              </div>

              {/* Input: Description */}
              <FormField id="description" label="Description" hint="Optional. Shown on the Customer Portal.">
                <textarea
                  className="textarea" id="description" name="description" placeholder="View, bed size, what's in the room"
                  value={values.description} onChange={handleChange}
                />
              </FormField>
            </div>
          </section>

          {/* Photos. TODO: turn on once the server can store them. */}
          <section className="card">
            <div className="card-head"><h2>Photos</h2><span className="hint">Photo upload isn't available yet</span></div>
            <div className="card-body">
              <div className="drop">
                <div className="stack">
                  <ImagePlus aria-hidden="true" />
                  <span>Drag photos here, or</span>
                  <button type="button" className="btn btn-sm" disabled>Choose photos</button>
                  <span className="hint">JPG, PNG or WebP, up to 5 MB each. The first photo is the cover.</span>
                </div>
              </div>
            </div>
          </section>

          {/* Input: Amenities */}
          <section className="card">
            <div className="card-head"><h2>Amenities</h2><span className="hint">Tap to add or remove</span></div>
            <div className="card-body">
              <div className="chips" role="group" aria-label="Amenities">
                {sortedAmenities.map(({ code, label }) => {
                  const on = values.amenityCodes.includes(code)
                  const AmenityIcon = AMENITY_ICONS[code] ?? Sparkles
                  return (
                    <button key={code} type="button" className={on ? 'chip on' : 'chip'} aria-pressed={on} onClick={() => toggleAmenity(code)}>
                      <AmenityIcon aria-hidden="true" />{label}
                    </button>
                  )
                })}
              </div>
            </div>
          </section>

          {/* Input: Discount package */}
          <section className="card">
            <div className="card-head"><h2>Discount</h2><Link className="hint" to="/discounts">Manage discounts</Link></div>
            <div className="card-body form">
              <FormField
                id="discountPackageId" label="Discount package"
                hint={canChooseDiscount
                  ? 'Only Premium customers get the discount. One package per room.'
                  : "Choosing a discount isn't available yet."}
              >
                <select
                  className="select" id="discountPackageId" name="discountPackageId"
                  value={values.discountPackageId} onChange={handleChange} disabled={!canChooseDiscount}
                >
                  <option value="">None</option>
                  {packages.map((pkg) => <option key={pkg.id} value={pkg.id}>{pkg.name} · {pkg.percent}% off</option>)}
                </select>
              </FormField>
            </div>
          </section>

          {/* Buttons */}
          <div className="actions" style={{ justifyContent: 'flex-end' }}>
            <Link className="btn btn-ghost" to={roomsPath}>Cancel</Link>
            <button type="submit" className="btn btn-primary" disabled={saving} aria-busy={saving}>
              {saving && <span className="spinner" aria-hidden="true" />}
              {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save room'}
            </button>
          </div>
        </div>

        {/* Live preview of what customers see */}
        <aside className="card">
          <div className="card-head"><h3>Customers see</h3></div>
          <div className="card-body stack">
            <span className="thumb cover"><Image aria-hidden="true" /></span>
            <div>
              <strong className={values.name ? undefined : 'muted'}>{values.name || 'Room name'}</strong>
              {values.bedType && <div className="hint">{previewDetails}</div>}
              {hasPrice ? (
                <>
                  <hr className="divider" />
                  <dl className="kv">
                    <dt>Everyone</dt><dd className="num">{cent2dollar(priceCents)} / night</dd>
                    <dt>Premium customers</dt><dd className="num"><strong>{cent2dollar(premiumCents)}</strong> / night</dd>
                  </dl>
                </>
              ) : (
                <div className="hint">Price shows here</div>
              )}
            </div>
          </div>
        </aside>
      </form>
    </>
  )
}
