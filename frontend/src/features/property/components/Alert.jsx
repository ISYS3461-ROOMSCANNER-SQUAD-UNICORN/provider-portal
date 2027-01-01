import { CircleAlert, CircleCheck } from 'lucide-react'

// Moves to the message when it appears, so it is seen after pressing Save at the bottom of a long form
const focusWhenShown = (element) => element?.focus()

// Message box. variant: 'danger' or 'success'.
export function Alert({ variant = 'danger', title, children, focus = false }) {
  const Icon = variant === 'success' ? CircleCheck : CircleAlert

  return (
    <div
      className={`alert alert-${variant}`}
      role={variant === 'success' ? 'status' : 'alert'}
      tabIndex={focus ? -1 : undefined}
      ref={focus ? focusWhenShown : undefined}
    >
      <Icon aria-hidden="true" />
      <div><strong>{title}</strong> {children}</div>
    </div>
  )
}
