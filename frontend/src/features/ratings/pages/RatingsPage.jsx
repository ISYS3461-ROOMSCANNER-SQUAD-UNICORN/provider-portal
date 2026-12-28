import CommentList from '../components/CommentList.jsx'
import PresetFeedback from '../components/PresetFeedback.jsx'
import ScoreCards from '../components/ScoreCards.jsx'
import { useRatingComments } from '../hooks/useRatingComments.js'
import { useRatingStatistics } from '../hooks/useRatingStatistics.js'
import './RatingsPage.css'

function Loading() {
  return (
    <div className="stack" role="status" aria-label="Loading ratings">
      <div className="card card-pad stack"><span className="skeleton tall" /><span className="skeleton" /></div>
      <div className="grid-3">
        {[1, 2, 3].map((card) => <div className="card card-pad stack" key={card}><span className="skeleton" /><span className="skeleton tall" /></div>)}
      </div>
      <div className="card card-pad stack"><span className="skeleton" /><span className="skeleton" /></div>
    </div>
  )
}

function Empty({ title, children }) {
  return (
    <section className="card empty">
      <span className="ico" aria-hidden="true">★</span>
      <h2>{title}</h2>
      <p>{children}</p>
    </section>
  )
}

function whatToDo(error) {
  if (error.status === 503) return "Customer Portal isn't responding right now. Try again in a few minutes."
  if (error.status === 401) return 'Log in to see your ratings.'
  return 'Check your connection and try again.'
}

function LoadError({ error, retry }) {
  return (
    <div className="stack">
      <div className="alert alert-danger" role="alert">
        <div><strong>Couldn't load ratings.</strong> {whatToDo(error)}
          <div className="alert-action"><button type="button" className="btn btn-sm" onClick={retry}>Try again</button></div></div>
      </div>
      <Empty title="Ratings unavailable right now">Ratings come from Customer Portal. They show again when it's reachable.</Empty>
    </div>
  )
}

function Ratings({ statistics }) {
  const comments = useRatingComments()
  const savedAt = new Date(statistics.savedAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })
  return (
    <div className="stack">
      {/* Comments always come fresh from CP, so when they fail the figures below are our saved copy. */}
      {comments.error?.status === 503 && (
        <div className="alert alert-warning" role="status">
          <div><strong>Customer Portal isn't responding.</strong> Showing ratings saved at {savedAt}. New reviews show up when it's back.</div>
        </div>
      )}
      <ScoreCards overall={statistics.overall} subcategories={statistics.subcategories} />
      <PresetFeedback options={statistics.presetFeedback} />
      <CommentList {...comments} />
    </div>
  )
}

export default function RatingsPage() {
  const { status, statistics, error, retry } = useRatingStatistics()
  return (
    <div className="ratings-page">
      <header className="page-head">
        <h1>Rating statistics</h1>
        <p className="sub">Reviews from Customer Portal for all your properties. Figures may be up to 10 minutes old.</p>
      </header>
      {status === 'loading' && <Loading />}
      {status === 'error' && <LoadError error={error} retry={retry} />}
      {status === 'ready' && (statistics.reviewCount === 0
        ? <Empty title="No reviews yet">No customer has reviewed your properties on Customer Portal yet. Statistics and comments appear here after the first review.</Empty>
        : <Ratings statistics={statistics} />)}
    </div>
  )
}
