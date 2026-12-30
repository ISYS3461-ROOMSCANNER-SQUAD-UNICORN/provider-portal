import { Link, useParams } from 'react-router'
import { Alert } from './Alert.jsx'
import { Button } from './Button.jsx'
import { FormField } from './FormField.jsx'
import useBranchForm from '../hooks/useBranchForm'
import LoadingSkeleton from './LoadingSkeleton.jsx'

const inputClass =
  'h-11 w-full rounded-[10px] border border-gray-300 bg-white px-3 text-base outline-none ' +
  'focus:border-[#235e55] focus:ring-2 focus:ring-[#235e55]/20 ' +
  'aria-invalid:border-red-600 ' +
  // Not "read-only:" here: CSS counts every <select> as read-only, so it would grey out the dropdowns too.
  // [&[readonly]]: only matches elements that really have the readonly attribute.
  '[&[readonly]]:bg-gray-100 [&[readonly]]:text-gray-500 disabled:bg-gray-100 disabled:text-gray-500'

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
      <div className="rounded-xl border border-[#dfe6e6] bg-white p-8">
        <p className="mb-4">
          <strong>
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
    <form
      noValidate
      onSubmit={handleSubmit}
      className="rounded-xl border border-[#dfe6e6] bg-white"
    >
      <div className="flex flex-col gap-6 p-8">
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
        <div className="grid grid-cols-1 gap-6 md:grid-cols-2">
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
        <div className="flex flex-col gap-2">
          <span className="text-sm font-medium text-gray-900">Time zone</span>
          <span className={displayTimeZone ? 'text-gray-900' : 'text-gray-500'}>
            {displayTimeZone ?? 'Shown after you choose a city'}
          </span>
          <span className="text-sm text-gray-500">
            Set from the city. Booking dates use this time zone.
          </span>
        </div>
      </div>

      {/* Buttons */}
      <div className="flex items-center justify-end gap-3 border-t border-[#dfe6e6] px-8 py-5">
        <Button as={Link} to="/properties" variant="secondary">
          Cancel
        </Button>
        <Button type="submit" disabled={saving}>
          {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save branch'}
        </Button>
      </div>
    </form>
  )
}