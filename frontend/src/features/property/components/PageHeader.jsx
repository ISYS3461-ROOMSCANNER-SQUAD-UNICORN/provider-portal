// Replaces the old FeatureWorkspace header. Title + description on the left,
// page-level actions (buttons) on the right, wrapping on narrow screens.
export function PageHeader({ title, description, actions }) {
  return (
    <div className="pp:flex pp:flex-wrap pp:items-end pp:justify-between pp:gap-4">
      <div>
        <h1 className="pp:text-[36px] pp:font-bold pp:leading-[1.14] pp:tracking-[-0.022em] pp:text-text">{title}</h1>
        {description && (
          <p className="pp:mt-3 pp:max-w-[64ch] pp:text-[20px] pp:leading-[1.4] pp:tracking-[-0.015em] pp:text-text-2">
            {description}
          </p>
        )}
      </div>
      {actions && <div className="pp:flex pp:shrink-0 pp:flex-wrap pp:items-center pp:gap-2">{actions}</div>}
    </div>
  )
}
