import { Link, useParams } from 'react-router'
import { Clock } from 'lucide-react'
import { Alert } from './Alert.jsx'
import { FormField } from './FormField.jsx'
import useBranchForm from '../hooks/useBranchForm'
import LoadingSkeleton from './LoadingSkeleton.jsx'

// "America/New_York" -> "America/New_York (Eastern Time)"
function timeZoneLabel(timeZone) {
  const name = new Intl.DateTimeFormat('en-US', { timeZone, timeZoneName: 'longGeneric' })
    .formatToParts().find((part) => part.type === 'timeZoneName').value
  return `${timeZone} (${name})`
}

export function BranchForm({ saved }) {
  // Get branch Id from URL param (verifying )
  const { branchId } = useParams()

  // -- Hooks --
  // General
  const {
    values, // Values in input fields
    fieldErrors, // Input value errors
    fieldErrorCount, // Input value error count
    submitCount, submitError, // Submit status and errors
    saving, // Save branch status
    isEdit, // Edit mode (true if editing existing branch, false if creating a branch)
    loading, // Loading status: get edit branch info
    error, // Error from any of the three backend requests: branch, countries, cities
    countries, cities, // Options for the country and city dropdowns
    handleChange, handleSubmit
  } = useBranchForm(branchId, saved)

  const selectedCity = cities.find((city) => String(city.id) === values.cityId)
  // The picked city wins; the saved time zone only applies while a city is still set
  const displayTimeZone = selectedCity?.timeZone ?? (values.cityId ? values.timeZone : undefined)

  // Edit mode: wait for getting edit branch info before showing the form.
  if (loading) {
    return <LoadingSkeleton label="Loading branch form" />
  }

  // Backend error: for displaying error returned from backend
  if (error) {
    const missing = error.status === 404
    return (
      <Alert title={missing ? error.message : "Couldn't load this form."}>
        {missing ? 'It may have been removed, or the link is wrong.' : 'Check your connection and try again.'}
        <Link className="btn btn-sm" to="/properties">Back to properties</Link>
      </Alert>
    )
  }

  return (
    <div className="split">
      <form className="card" noValidate onSubmit={handleSubmit}>
        <div className="card-body form">
          {/* Error summary. The key shows it again each time Save is pressed. */}
          {submitCount > 0 && fieldErrorCount > 0 && (
            <Alert key={submitCount} focus title={fieldErrorCount === 1 ? '1 field needs fixing.' : `${fieldErrorCount} fields need fixing.`}>
              Nothing was saved.
            </Alert>
          )}
          {/* The server could not save it */}
          {submitError && <Alert focus title="Couldn't save the branch.">{submitError} Nothing was saved.</Alert>}

          {/* Branch name */}
          <FormField
            id="name" label="Branch name" required
            hint="Customers see this next to your hotel name." error={fieldErrors.name}
          >
            <input
              className="input" id="name" name="name" placeholder="e.g. New York Midtown"
              value={values.name} onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.name)} aria-describedby={fieldErrors.name && 'name-err'}
            />
          </FormField>

          {/* Street address */}
          <FormField id="address" label="Street address" required error={fieldErrors.address}>
            <input
              className="input" id="address" name="address" placeholder="Street, number, ZIP or postal code"
              value={values.address} onChange={handleChange}
              aria-invalid={Boolean(fieldErrors.address)} aria-describedby={fieldErrors.address && 'address-err'}
            />
          </FormField>

          {/* Country and city (locked when editing if the branch has rooms) */}
          <div className="grid-2">
            {isEdit && values.hasRoomListings ? (
              <>
                <FormField id="countryCode" label="Country">
                  <input className="input" id="countryCode" value={values.countryName} readOnly />
                </FormField>
                <FormField
                  id="cityId" label="City"
                  hint="Locked because this branch has rooms. To open in another city, add a new branch."
                >
                  <input className="input" id="cityId" value={values.cityName ?? ''} readOnly />
                </FormField>
              </>
            ) : (
              <>
                <FormField
                  id="countryCode" label="Country" required
                  hint="RoomScanner serves the USA and Canada only." error={fieldErrors.countryCode}
                >
                  <select
                    className="select" id="countryCode" name="countryCode"
                    value={values.countryCode} onChange={handleChange}
                    aria-invalid={Boolean(fieldErrors.countryCode)} aria-describedby={fieldErrors.countryCode && 'countryCode-err'}
                  >
                    <option value="">Choose a country</option>
                    {countries.map((country) => <option key={country.code} value={country.code}>{country.name}</option>)}
                  </select>
                </FormField>

                <FormField
                  id="cityId" label="City" required
                  hint="Can't be changed once the branch has rooms." error={fieldErrors.cityId}
                >
                  <select
                    className="select" id="cityId" name="cityId"
                    value={values.cityId} onChange={handleChange} disabled={!values.countryCode}
                    aria-invalid={Boolean(fieldErrors.cityId)} aria-describedby={fieldErrors.cityId && 'cityId-err'}
                  >
                    <option value="">{values.countryCode ? 'Choose a city' : 'Choose a country first'}</option>
                    {cities
                      // Filters cities with the same countryCode -> prevents old cities entries from lingering
                      .filter((city) => city.countryCode === values.countryCode)
                      .map((city) => <option key={city.id} value={city.id}>{city.name}</option>)}
                  </select>
                </FormField>
              </>
            )}
          </div>

          {/* Time zone: set from the city, never typed */}
          <div className="field">
            <span className="label">Time zone</span>
            <div className={displayTimeZone ? 'row' : 'row muted'}>
              <Clock aria-hidden="true" />
              {displayTimeZone ? timeZoneLabel(displayTimeZone) : 'Shown after you choose a city'}
            </div>
            <span className="hint">Set from the city. Booking dates use this time zone.</span>
          </div>
        </div>

        {/* Buttons */}
        <div className="card-foot">
          <Link className="btn btn-ghost" to="/properties">Cancel</Link>
          <button type="submit" className="btn btn-primary" disabled={saving} aria-busy={saving}>
            {saving && <span className="spinner" aria-hidden="true" />}
            {saving ? 'Saving…' : isEdit ? 'Save changes' : 'Save branch'}
          </button>
        </div>
      </form>

      <aside className="card card-pad stack">
        <h2>Before you save</h2>
        <p className="muted">Pick the city from the list so customers searching that city find this branch.</p>
        <p className="muted">Need a city that isn't listed? Contact the RoomScanner team. Only USA and Canada cities are available.</p>
        {isEdit && <Link to={`/properties/${branchId}/rooms`}>View rooms in this branch</Link>}
      </aside>
    </div>
  )
}
