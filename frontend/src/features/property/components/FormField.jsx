import { CircleAlert } from 'lucide-react'

// Form Field component: label on top, hint or error below.
// The input inside points at the error with aria-describedby={`${id}-err`}.
export function FormField({ id, label, required, hint, error, children }) {
  return (
    <div className="field">
      <label htmlFor={id}>
        {label} {required && <span className="req">*</span>}
      </label>
      {children}
      {error ? (
        <span className="err" id={`${id}-err`}><CircleAlert aria-hidden="true" />{error}</span>
      ) : (
        hint && <span className="hint">{hint}</span>
      )}
    </div>
  )
}
