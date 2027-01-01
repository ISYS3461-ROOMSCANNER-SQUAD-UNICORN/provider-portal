// Button styles follow the mock's .btn family: gray fill by default, pink for the main action,
// text-only for "ghost" (Cancel, icon buttons), solid red for destructive actions.
// size="sm" gives the smaller 32px button used in table rows.
export function Button({
    as: Component = "button",
    variant = "primary",
    size = "md",
    className = "",
    ...props}) {
  const buttonClass = [
    'pp:inline-flex pp:items-center pp:justify-center pp:gap-1.5 pp:whitespace-nowrap pp:no-underline',
    'pp:transition-colors pp:rounded-[10px] pp:font-medium pp:tracking-[-0.01em]',
    'pp:hover:no-underline pp:disabled:opacity-30 pp:disabled:cursor-not-allowed',
    'pp:[&_svg]:size-4 pp:[&_svg]:shrink-0',
    getSizeStyles(size),
    getVariantStyles(variant),
    className,
  ].join(' ')

  return (
    <Component
      {...props}
      className={buttonClass}
    />
  )
}

function getSizeStyles(size) {
  return size === 'sm'
    ? 'pp:h-8 pp:px-3.5 pp:text-[14px] pp:rounded-[8px]'
    : 'pp:h-10 pp:px-[18px] pp:text-[16px]'
}

function getVariantStyles(variant) {
  switch (variant) {
    case "primary":
      return "pp:bg-accent-fill pp:text-on-fill pp:hover:bg-accent-fill-hover"
    case "secondary":
      return "pp:bg-fill pp:text-text pp:hover:bg-fill-hover"
    case "ghost":
      return "pp:bg-transparent pp:text-accent-text pp:hover:bg-fill"
    case "danger":
      return "pp:bg-st-cancelled pp:text-on-fill pp:hover:bg-danger-text"
    default:
      throw new Error(`Invalid variant: ${variant}`)
  }
}
