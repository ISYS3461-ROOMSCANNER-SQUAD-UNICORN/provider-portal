
export function Button({
    children,
    className = '',
    ...props
}) {
    const buttonClass = `btn ${className}`

    // Otherwise, render a normal button
    return (
        <button
            className={buttonClass}
            {...props}
        >
            {children}
        </button>
    )
}