import { useState } from 'react'

const starGroups = [['4-5', '4–5 stars'], ['3', '3 stars'], ['1-2', '1–2 stars']]
const subcategories = [['service', 'Service'], ['friendliness', 'Friendliness'], ['room', 'Room']]

/** Counts and percentages come from CP as they are (PP-RATING-M01, D16). */
export default function PresetFeedback({ options }) {
  const [starGroup, setStarGroup] = useState('4-5')
  return (
    <section className="card">
      <div className="card-head">
        <h2>What guests mention</h2>
        <div className="tabs" role="group" aria-label="Star group">
          {starGroups.map(([value, label]) => (
            <button key={value} type="button" className={value === starGroup ? 'on' : undefined}
              aria-pressed={value === starGroup} onClick={() => setStarGroup(value)}>{label}</button>
          ))}
        </div>
      </div>
      <div className="card-body">
        <div className="opts">
          {subcategories.map(([key, name]) => {
            const shown = options.filter((option) => option.subcategory === key && option.starGroup === starGroup)
            return (
              <section key={key} aria-label={`${name} feedback`}>
                <h3>{name}</h3>
                {shown.length === 0 && <p className="hint">No feedback for this star group.</p>}
                {shown.map(({ optionId, label, count, percentage }) => (
                  <div className="opt" key={optionId}>
                    <span>{label}</span>
                    <span className="num">{count} · {percentage === null ? '—' : `${percentage}%`}</span>
                    <div className="track"><i style={{ width: `${percentage ?? 0}%` }} /></div>
                  </div>
                ))}
              </section>
            )
          })}
        </div>
        <p className="note">Each option shows how many reviews picked it, then the percentage of reviews in that star group. Guests can pick none, one or both options, so a group doesn't add up to 100%.</p>
      </div>
    </section>
  )
}
