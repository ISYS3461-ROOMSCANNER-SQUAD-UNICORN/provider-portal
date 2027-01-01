import { Link, useParams } from 'react-router'
import { Alert } from './Alert.jsx'
import { Button } from './Button.jsx'
import { FormField } from './FormField.jsx'
import useBranchForm from '../hooks/useBranchForm'
import LoadingSkeleton from './LoadingSkeleton.jsx'

const inputClass =
  'pp:h-11 pp:w-full pp:rounded-[10px] pp:border pp:border-line-strong pp:bg-card pp:px-3.5 pp:text-[16px] pp:text-text pp:outline-none ' +
  'pp:placeholder:text-text-3 pp:placeholder:opacity-80 ' +
  'pp:focus:border-accent pp:focus:ring-4 pp:focus:ring-accent/20 ' +
  'pp:aria-invalid:border-st-cancelled ' +
  // Not "read-only:" here: CSS counts every <select> as read-only, so it would grey out the dropdowns too.
  // [&[readonly]]: only matches elements that really have the readonly attribute.
  'pp:[&[readonly]]:bg-raised pp:[&[readonly]]:text-text-2 pp:disabled:bg-raised pp:disabled:text-text-2'

// Whole form is one borderless white section, like the mock's .card
const SECTION = 'pp:rounded-[12px] pp:bg-card'

export function BranchForm() {
  // Get branch Id from URL param (verifying )
  const { branchId } = useParams()

  // -- Hooks --
  // General
  const {
    values, // Values in input fields
    fieldErrors, // Input value errors
    fieldErrorCount, // Input value error count
    submitted, submitError, // Submit status and errors
    saving, // Save branch status
    isEdit, // Edit mode (true if editing existing branch, false if creating a branch)
    loading, // Loading status: get edit branch info
    error, // Error from any of the three backend requests: branch, countries, cities
    countries, cities, // Options for the country and city dropdowns
    handleChange, handleSubmit
  } = useBranchForm(branchId)

  const selectedCity = cities.find((city) => String(city.id) === values.cityId)
  // The picked city wins; the saved time zone only applies while a city is still set
  const displayTimeZone = selectedCity?.timeZone ?? (values.cityId ? values.timeZone : undefined)

  // Edit mode: wait for getting edit branch info before showing the form.
  if (loading) {
    return <LoadingSkeleton />
  }

  // Backend error: for displaying error returned from backend
  if (error) {
    return (
      <div className={`${SECTION} pp:p-8`}>
        <p className="pp:mb-4 pp:text-text">
          <strong className="pp:font-semibold">
            {error.status === 404 ? error.message : "Couldn't load this form."}
          </strong>{' '}
          <br />
          {error.status === 404
            ? 'It may have been removed, or the link is wrong.'
            : 'Check your connection and try again.'}
        </p>
        <Button as={Link} to="/properties" variant="secondary">
          Back to branches
        </Button>
      </div>
    )
  }

  return (
    <div className="pp:grid pp:grid-cols-1 pp:items-start pp:gap-6 pp:lg:grid-cols-3">
      <form
        noValidate
        onSubmit={handleSubmit}
        className={`${SECTION} pp:lg:col-span-2`}
      >
        <div className="pp:flex pp:flex-col pp:gap-6 pp:p-8">
          {/* Error summary */}
          {submitted && fieldErrorCount > 0 && (
            <Alert title={fieldErrorCount === 1 ? '1 field needs fixing.' : `${fieldErrorCount} fields need fixing.`}>
              Nothing was saved.
            </Alert>
          )}
          {/* The server could not save it */}
          {submitError && (
            <Alert title="Couldn't save the branch.">
              {submitError} Nothing was saved.
            </Alert>
          )}

          {/* Branch name */}
          <FormField
            id="name"
            label="Branch name"
            required
            hint="Customers see this next to your hotel name."
            error={fieldErrors.name}
          >
            <input
              id="name"
              name="name"
              className={inputClass}
              placeholder="e.g. New York Midtown"
              value={values.name}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.name)}
            />
          </FormField>

          {/* Street address */}
          <FormField id="address" label="Street address" required error={fieldErrors.address}>
            <input
              id="address"
              name="address"
              className={inputClass}
              placeholder="Street, number, ZIP or postal code"
              value={values.address}
              onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.address)}
            />
          </FormField>

          {/* Country and city (locked when editing if the branch has rooms) */}
          <div className="pp:grid pp:grid-cols-1 pp:gap-6 pp:md:grid-cols-2">
            {isEdit && values.hasRoomListings ? (
              <>
                <FormField id="countryCode" label="Country">
                  <input
                    id="countryCode"
                    className={inputClass}
                    value={values.countryName}
                    readOnly
                  />
                </FormField>
                <FormField
                  id="cityId"
                  label="City"
                  hint="This branch has room listings! To open in another country or city, add a new branch."
                >
                  <input
                    id="cityId"
                    className={inputClass}
                    value={values.cityName ?? ''}
                    readOnly
                  />
                </FormField>
              </>
            ) : (
              <>
                <FormField
                  id="countryCode"
                  label="Country"
                  required
                  hint="RoomScanner serves the USA and Canada only."
                  error={fieldErrors.countryCode}
                >
                  <select
                    id="countryCode"
                    name="countryCode"
                    className={inputClass}
                    value={values.countryCode}
                    onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.countryCode)}
                  >
                    <option value="">Choose a country</option>
                    {countries.map((country) => (
                      <option key={country.code} value={country.code}>
                        {country.name}
                      </option>
                    ))}
                  </select>
                </FormField>

                <FormField
                  id="cityId"
                  label="City"
                  required
                  hint="Can't be changed once the branch has room listings."
                  error={fieldErrors.cityId}
                >
                  <select
                    id="cityId"
                    name="cityId"
                    className={inputClass}
                    value={values.cityId}
                    onChange={handleChange}
                    disabled={!values.countryCode}
                    aria-invalid={Boolean(fieldErrors.cityId)}
                  >
                    <option value="">
                      {values.countryCode ? 'Choose a city' : 'Choose a country first'}
                    </option>
                    {cities
                      // Filters cities with the same countryCode -> prevents old cities entries from lingering
                      .filter((city) => city.countryCode === values.countryCode)
                      .map((city) => (
                        <option key={city.id} value={city.id}>
                          {city.name}
                        </option>
                    ))}
                  </select>
                </FormField>
              </>
            )}
          </div>

          {/* Time zone: set from the city, never typed */}
          <div className="pp:flex pp:flex-col pp:gap-2">
            <span className="pp:text-[14px] pp:font-medium pp:text-text">Time zone</span>
            <span className={displayTimeZone ? 'pp:text-text' : 'pp:text-text-2'}>
              {displayTimeZone ?? 'Shown after you choose a city'}
            </span>
            <span className="pp:text-[14px] pp:text-text-3">
              Set from the city. Booking dates use this time zone.
            </span>
          </div>
        </div>

        {/* Buttons */}
        <div className="pp:flex pp:items-center pp:justify-end pp:gap-2 pp:px-8 pp:pb-8 pp:pt-2">
          <Button as={Link} to="/properties" variant="ghost">
            Cancel
          </Button>
          <Button type="submit" disabled={saving}>
            {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save branch'}
          </Button>
        </div>
      </form>

      {/* Aside: helper copy, matching the mock's "Before you save" card */}
      <aside className={`${SECTION} pp:flex pp:flex-col pp:gap-3 pp:p-6`}>
        <h2 className="pp:text-[20px] pp:font-semibold pp:text-text">Before you save</h2>
        <p className="pp:text-[16px] pp:text-text-2">
          Pick the city from the list so customers searching that city find this branch.
        </p>
        <p className="pp:text-[16px] pp:text-text-2">
          Need a city that isn't listed? Contact the RoomScanner team. Only USA and Canada cities are available.
        </p>
        {isEdit && (
          <Link to={`/properties/${branchId}/rooms`} className="pp:text-[16px] pp:font-medium pp:text-accent-text pp:no-underline pp:hover:underline">
            View rooms in this branch
          </Link>
        )}
      </aside>
    </div>
  )
}
