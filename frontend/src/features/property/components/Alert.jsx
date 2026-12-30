import { X } from 'lucide-react'

const STYLES = {
  error: 'bg-red-50 text-red-700',
  success: 'bg-green-50 text-green-800',
}

// Message box. variant picks the color; pass onDismiss to show a close button.
export function Alert({ variant = 'error', title, children, onDismiss }) {
  return (
    <div className={`flex items-start justify-between gap-4 rounded-[10px] p-4 ${STYLES[variant]}`}>
      <p>
        {title && <strong>{title}</strong>} {children}
      </p>
      {onDismiss && (
        <button type="button" onClick={onDismiss} className="shrink-0 rounded p-1 hover:bg-black/5">
          <X className="size-4" />
        </button>
      )}
    </div>
  )
}