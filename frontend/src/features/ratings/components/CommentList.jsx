import Stars from './Stars.jsx'

export default function CommentList({ status, comments, nextCursor, page, showNext, showPrevious, retry }) {
  return (
    <section className="card" aria-busy={status === 'loading'} aria-label="Comments">
      <div className="card-head"><h2>Comments</h2></div>
      <div className="card-body">
        {status === 'loading' && <div className="stack" role="status" aria-label="Loading comments"><span className="skeleton" /><span className="skeleton" /></div>}
        {status === 'error' && (
          <div className="row"><span className="muted">Couldn't load comments.</span>
            <button type="button" className="btn btn-sm" onClick={retry}>Try again</button></div>
        )}
        {status === 'ready' && comments.length === 0 && <p className="muted">No comments yet.</p>}
        {comments.map(({ reviewId, overallScore, comment, reviewerDisplayName }) => (
          <article className="comment" key={reviewId}>
            <span className="avatar" aria-hidden="true">{reviewerDisplayName.slice(0, 2).toUpperCase()}</span>
            <div>
              <div className="who"><strong>{reviewerDisplayName}</strong><Stars value={overallScore} /></div>
              <p>{comment}</p>
            </div>
          </article>
        ))}
      </div>
      {(page > 1 || nextCursor) && (
        <div className="card-foot">
          <span className="hint">Page {page}</span>
          <div className="row">
            <button type="button" className="btn btn-sm" disabled={page === 1 || status === 'loading'} onClick={showPrevious}>Previous</button>
            <button type="button" className="btn btn-sm" disabled={!nextCursor} onClick={showNext}>Next</button>
          </div>
        </div>
      )}
    </section>
  )
}
