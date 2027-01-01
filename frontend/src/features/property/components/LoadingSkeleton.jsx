// label says what is loading, for screen readers
export default function LoadingSkeleton({ label }) {
  return (
    <section className="card" aria-busy="true" aria-label={label}>
      <div className="card-body stack">
        <span className="skeleton" style={{ width: '40%' }} />
        <span className="skeleton" />
        <span className="skeleton" style={{ width: '85%' }} />
      </div>
    </section>
  )
}
