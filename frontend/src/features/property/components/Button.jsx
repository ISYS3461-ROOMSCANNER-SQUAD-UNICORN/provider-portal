export function Button({ 
    as: Component = "button", 
    variant = "primary", 
    className = "", 
    ...props}) {
  const buttonClass = `inline-flex items-center justify-center border no-underline transition-colors rounded-[10px] h-10 px-4 font-medium disabled:opacity-30 disabled:cursor-not-allowed ${getVariantStyles(variant)} ${className}`
  return (
    <Component
      {...props}
      className={buttonClass}
    />
  )
}

function getVariantStyles(variant) {
  switch (variant) {
    case "primary":
      return "bg-[#235e55] border-[#235e55] text-white! hover:bg-[#18473f]"
    case "secondary":
      return "bg-white border-[#235e55] text-[#235e55]! hover:bg-[#edf4f0]"
    case "danger":
      return "bg-red-700 border-red-700 text-white! hover:bg-red-800"
    default:
      throw new Error(`Invalid variant: ${variant}`)
  }
}