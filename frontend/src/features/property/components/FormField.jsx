// Form Field component: label on top, hint or error below
export function FormField({ id, label, required, hint, error, children }) {
  return (
    <div className="pp:flex pp:flex-col pp:gap-2">
      <label htmlFor={id} className="pp:text-[14px] pp:font-medium pp:text-text">
        {label}
        {required && <span className="pp:ml-1 pp:text-accent-text">*</span>}
      </label>
      {children}
      {error ? (
        <span className="pp:flex pp:items-center pp:gap-1.5 pp:text-[14px] pp:text-danger-text">{error}</span>
      ) : (
        hint && <span className="pp:text-[14px] pp:text-text-3">{hint}</span>
      )}
    </div>
  )
}
