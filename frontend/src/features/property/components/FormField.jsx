// Form Field component: label on top, hint or error below
export function FormField({ id, label, required, hint, error, children }) {
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-sm font-medium text-gray-900">
        {label}
        {required && <span className="ml-1 text-[#235e55]">*</span>}
      </label>
      {children}
      {error ? (
        <span className="text-sm text-red-700">{error}</span>
      ) : (
        hint && <span className="text-sm text-gray-500">{hint}</span>
      )}
    </div>
  )
}