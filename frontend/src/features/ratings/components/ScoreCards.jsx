import Stars from './Stars.jsx'

const subcategoryNames = [['service', 'Service'], ['friendliness', 'Friendliness'], ['room', 'Room']]

function reviews(count) {
  return `${count} ${count === 1 ? 'review' : 'reviews'}`
}

/** CP's averages. A null average means nobody gave that rating, so it shows as a dash, never 0. */
export default function ScoreCards({ overall, subcategories }) {
  return (
    <>
      <section className="card overall" aria-label="Overall rating">
        <div className="score num">{overall.average?.toFixed(1) ?? '—'}</div>
        <div>
          {overall.average !== null && <Stars value={overall.average} />}
          <div className="hint">out of 5 · {reviews(overall.ratingCount)}</div>
        </div>
      </section>
      <div className="grid-3">
        {subcategoryNames.map(([key, name]) => {
          const { average, ratingCount } = subcategories[key]
          return (
            <section className="card sub-score" key={key} aria-label={`${name} rating`}>
              <span className="muted">{name}</span>
              <div className="big num">{average?.toFixed(1) ?? '—'} <small>/ 5</small></div>
              {average !== null && <Stars value={average} />}
              <span className="hint">{ratingCount === 0 ? 'No ratings yet' : reviews(ratingCount)}</span>
            </section>
          )
        })}
      </div>
    </>
  )
}
