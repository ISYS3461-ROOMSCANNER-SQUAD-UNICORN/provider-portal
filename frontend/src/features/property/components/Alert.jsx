import { CircleAlert, CircleCheck, X } from 'lucide-react'

// Tinted message boxes, same as the mock's .alert-danger / .alert-success
const STYLES = {
  error: 'pp:bg-danger-tint pp:text-danger-text',
  success: 'pp:bg-success-tint pp:text-success-text',
}

const ICONS = {
  error: CircleAlert,
  success: CircleCheck,
}

// Message box. variant picks the color; pass onDismiss to show a close button.
export function Alert({ variant = 'error', title, children, onDismiss }) {
  const Icon = ICONS[variant]

  return (
    <div className={`pp:flex pp:items-start pp:gap-3 pp:rounded-[12px] pp:px-6 pp:py-5 pp:text-[16px] ${STYLES[variant]}`}>
      <Icon className="pp:mt-0.5 pp:size-[18px] pp:shrink-0" aria-hidden="true" />
      <p className="pp:flex-1">
        {title && <strong className="pp:font-semibold">{title}</strong>} {children}
      </p>
      {onDismiss && (
        <button type="button" onClick={onDismiss} className="pp:shrink-0 pp:rounded pp:p-1 pp:text-current pp:opacity-70 pp:hover:opacity-100">
          <X className="pp:size-4" />
        </button>
      )}
    </div>
  )
}
