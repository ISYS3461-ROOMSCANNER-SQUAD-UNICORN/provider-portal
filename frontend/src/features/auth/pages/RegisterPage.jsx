import { useState } from 'react'
import { Link } from 'react-router'
import useAccountRegistration from '../hooks/useAccountRegistration.js'
import './AuthPages.css'

const phoneCodes = [
  ['US +1', '+1'], ['CA +1', '+1'], ['UK +44', '+44'], ['AU +61', '+61'], ['VN +84', '+84'],
]
const residenceCountries = [
  ['United States', 'US'], ['Canada', 'CA'], ['United Kingdom', 'GB'],
  ['Australia', 'AU'], ['Vietnam', 'VN'],
]

export default function RegisterPage() {
  const registration = useAccountRegistration()
  const [form, setForm] = useState({
    email: '', phone: '', dialingCode: '+1', countryOfResidence: '',
    companyName: '', address: '', password: '', repeatPassword: '',
  })
  const [localErrors, setLocalErrors] = useState({})
  const [localError, setLocalError] = useState('')

  function update(field, value) {
    setForm(current => ({ ...current, [field]: value }))
    setLocalErrors(current => ({ ...current, [field]: '' }))
  }

  function validate() {
    const errors = {}
    if (!form.email.trim()) errors.email = 'Enter your email address.'
    else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) errors.email = 'Enter a valid email address.'
    if (!form.phone.trim()) errors.phone = 'Enter your phone number.'
    else if (!/^\d{1,12}$/.test(form.phone)) errors.phone = 'Use up to 12 digits after the country code.'
    if (!form.countryOfResidence) errors.countryOfResidence = 'Choose your country of residence.'
    if (!form.companyName.trim()) errors.companyName = 'Enter your company name.'
    if (!form.address.trim()) errors.address = 'Enter your address.'
    if (!/^(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,}$/.test(form.password)) {
      errors.password = 'Use at least 8 characters with an uppercase letter, a number and a special character.'
    }
    if (form.repeatPassword !== form.password) errors.repeatPassword = "Passwords don't match. Type the same password again."
    setLocalErrors(errors)
    setLocalError(Object.keys(errors).length ? 'Fix the fields marked below.' : '')
    return Object.keys(errors).length === 0
  }

  async function submit(event) {
    event.preventDefault()
    setLocalError('')
    if (!validate()) return
    await registration.submit({
      email: form.email.trim(),
      phone: `${form.dialingCode}${form.phone}`,
      countryOfResidence: form.countryOfResidence,
      companyName: form.companyName.trim(),
      address: form.address.trim(),
      password: form.password,
      repeatPassword: form.repeatPassword,
    })
  }

  function useAnotherEmail() {
    registration.reset()
    setForm({
      email: '', phone: '', dialingCode: '+1', countryOfResidence: '',
      companyName: '', address: '', password: '', repeatPassword: '',
    })
    setLocalErrors({})
    setLocalError('')
  }

  const errors = { ...localErrors, ...registration.fieldErrors }
  const activationSent = ['sent', 'resent', 'resending'].includes(registration.status)

  return (
    <main className="auth-page">
      <div className="auth">
        <div className="auth-card">
          <div className="auth-brand">
            <span className="logo" aria-hidden="true"><BedIcon /></span>
            <span>RoomScanner Provider Portal</span>
          </div>
          {activationSent
            ? <ActivationSent registration={registration} onUseAnotherEmail={useAnotherEmail} />
            : <section className="card">
              <div className="card-body stack">
                <div>
                  <h1>Create your provider account</h1>
                  <p className="sub muted">One account for your hotel. You can add branches and rooms after you log in.</p>
                </div>
                {registration.duplicateEmail && (
                  <div className="alert alert-danger" role="alert">
                    <strong>This email already has an account.</strong>{' '}
                    <Link to="/login">Log in</Link> or use another email.
                  </div>
                )}
                {(localError || registration.formError) && !registration.duplicateEmail && (
                  <div className="alert alert-danger" role="alert">{registration.formError || localError}</div>
                )}
                <form className="form" onSubmit={submit} noValidate>
                <div className="field">
                  <label htmlFor="email">Email <span className="req">*</span></label>
                  <input
                    className="input" id="email" type="email" autoComplete="email" required
                    placeholder="frontdesk@harbormist.com" value={form.email}
                    aria-invalid={Boolean(errors.email)} aria-describedby={errors.email ? 'email-error' : undefined}
                    onChange={event => update('email', event.target.value)}
                  />
                  {errors.email && <span className="err" id="email-error">{errors.email}</span>}
                </div>
                  <div className="field">
                    <label htmlFor="phone">Phone <span className="req">*</span></label>
                    <div className="phone">
                      <select
                        className="select" id="phone-code" aria-label="Country calling code"
                        value={form.dialingCode} onChange={event => update('dialingCode', event.target.value)}
                      >
                        {phoneCodes.map(([label, code], index) => <option key={`${label}-${index}`} value={code}>{label}</option>)}
                      </select>
                      <input
                        className="input" id="phone" type="tel" inputMode="numeric" autoComplete="tel-national"
                        placeholder="212 555 0148" value={form.phone} required
                        aria-invalid={Boolean(errors.phone)} aria-describedby={errors.phone ? 'phone-error' : 'phone-hint'}
                        onChange={event => update('phone', event.target.value.replace(/\D/g, '').slice(0, 12))}
                      />
                    </div>
                    <span className={errors.phone ? 'err' : 'hint'} id={errors.phone ? 'phone-error' : 'phone-hint'}>
                      {errors.phone || 'Digits only after the country code, up to 12.'}
                    </span>
                  </div>
                  <div className="field">
                    <label htmlFor="country">Country of residence <span className="req">*</span></label>
                    <select
                      className="select" id="country" autoComplete="country-name" required
                      value={form.countryOfResidence}
                      aria-invalid={Boolean(errors.countryOfResidence)}
                      aria-describedby={errors.countryOfResidence ? 'country-error' : 'country-hint'}
                      onChange={event => update('countryOfResidence', event.target.value)}
                    >
                      <option value="">Choose a country</option>
                      {residenceCountries.map(([name, code]) => <option key={code} value={code}>{name}</option>)}
                    </select>
                    <span className={errors.countryOfResidence ? 'err' : 'hint'} id={errors.countryOfResidence ? 'country-error' : 'country-hint'}>
                      {errors.countryOfResidence || 'Where you live. It can differ from your phone code and your hotel’s country.'}
                    </span>
                  </div>
                  <Field id="company" label="Company name" value={form.companyName} error={errors.companyName}
                    autoComplete="organization" placeholder="Harbor Mist Hotel"
                    onChange={value => update('companyName', value)} />
                  <Field id="address" label="Address" value={form.address} error={errors.address}
                    autoComplete="street-address" placeholder="221 W 44th St, New York, NY 10036"
                    onChange={value => update('address', value)} />
                  <div className="field">
                    <label htmlFor="password">Password <span className="req">*</span></label>
                    <input
                      className="input" id="password" type="password" autoComplete="new-password"
                      value={form.password} required aria-invalid={Boolean(errors.password)}
                      aria-describedby={errors.password ? 'password-error' : 'password-hint'}
                      onChange={event => update('password', event.target.value)}
                    />
                    <span className={errors.password ? 'err' : 'hint'} id={errors.password ? 'password-error' : 'password-hint'}>
                      {errors.password || 'At least 8 characters, with 1 uppercase letter, 1 number and 1 special character.'}
                    </span>
                  </div>
                  <Field id="repeat-password" label="Repeat password" type="password" value={form.repeatPassword}
                    error={errors.repeatPassword} autoComplete="new-password"
                    onChange={value => update('repeatPassword', value)} />
                  <button className="btn btn-primary btn-block" type="submit" disabled={registration.status === 'submitting'}>
                    {registration.status === 'submitting' ? 'Creating account…' : 'Create account'}
                  </button>
                </form>
              </div>
            </section>}
          {!activationSent && <p className="auth-foot">Already have an account? <Link to="/login">Log in</Link></p>}
        </div>
      </div>
    </main>
  )
}

function Field({ id, label, value, error, type = 'text', autoComplete, placeholder, onChange }) {
  const errorId = `${id}-error`
  return (
    <div className="field">
      <label htmlFor={id}>{label} <span className="req">*</span></label>
      <input
        className="input" id={id} type={type} autoComplete={autoComplete}
        placeholder={placeholder} value={value} required
        aria-invalid={Boolean(error)} aria-describedby={error ? errorId : undefined}
        onChange={event => onChange(event.target.value)}
      />
      {error && <span className="err" id={errorId}>{error}</span>}
    </div>
  )
}

function ActivationSent({ registration, onUseAnotherEmail }) {
  async function resend() {
    await registration.resend()
  }

  return (
    <section className="card">
      <div className="card-body empty">
        <span className="ico" aria-hidden="true"><MailIcon /></span>
        <h1>{registration.status === 'resent' ? 'We sent a new link' : 'Check your email'}</h1>
        <p>
          {registration.status === 'resent'
            ? <>Check <strong>{registration.email}</strong>. Older links no longer work.</>
            : <>We sent an activation link to <strong>{registration.email}</strong>. Open it within 24 hours to activate your account. You can log in after that.</>}
        </p>
        {registration.formError && <div className="alert alert-danger" role="alert">{registration.formError}</div>}
        <div className="row">
          <button className="btn" type="button" disabled={registration.status === 'resending'} onClick={resend}>
            {registration.status === 'resending' ? 'Sending…' : 'Resend link'}
          </button>
          <button className="btn btn-ghost" type="button" onClick={onUseAnotherEmail}>Use another email</button>
        </div>
        <p className="hint">Open the link in the activation email to activate your account.</p>
      </div>
    </section>
  )
}

function BedIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <path d="M3 18v-6a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2v6M3 14h18M5 10V6h5a3 3 0 0 1 3 3v1M3 18v2m18-2v2" />
  </svg>
}

function MailIcon() {
  return <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.75" aria-hidden="true">
    <path d="M4 6h16v12H4zM4 7l8 6 8-6" />
  </svg>
}
