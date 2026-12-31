import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { getBooking, updateBooking } from '../api/bookings.js'

// Check-in is a date at the property, so compare it with today's date there. en-CA writes YYYY-MM-DD.
function beforeCheckIn({ checkIn, propertyTimeZone }) {
  return new Intl.DateTimeFormat('en-CA', { timeZone: propertyTimeZone }).format(new Date()) < checkIn
}

export default function BookingDetailPage() {
  const { id } = useParams()
  return <BookingDetails key={id} id={id} />
}

function BookingDetails({ id }) {
  const navigate = useNavigate()
  const { state } = useLocation()
  const [confirmArchive, setConfirmArchive] = useState(false)
  const [booking, setBooking] = useState(null)
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)
  const [attempt, setAttempt] = useState(0)
  const [confirmDecline, setConfirmDecline] = useState(false)
  const [confirmCancel, setConfirmCancel] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    getBooking(id, controller.signal).then(setBooking).catch(e => {
      if (!controller.signal.aborted) setError(e.message)
    })
    return () => controller.abort()
  }, [id, attempt])

  async function decide(decision) {
    setBusy(true)
    setError('')
    try {
      setBooking(await updateBooking(id, 'decision', { decision }))
      setConfirmDecline(false)
      setConfirmCancel(false)
    } catch (e) {
      setError(e.message)
      setAttempt(n => n + 1)
    } finally {
      setBusy(false)
    }
  }

  async function archive() {
    setBusy(true)
    try {
      await updateBooking(id, 'archive')
      navigate('/bookings?status=archived')
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return <section className="panel">
    <Link to="/bookings">Back to bookings</Link>
    <h1>Booking details</h1>
    {error && <p role="alert">{error} <button onClick={() => { setError(''); setAttempt(n => n + 1) }}>Try again</button></p>}
    {!booking && !error && <p role="status">Loading booking…</p>}
    {booking && <>
      <h2>{booking.roomName} · {booking.branchName}</h2>
      <p>{booking.branchAddress} · {booking.city}</p>
      <p>{booking.checkIn} – {booking.checkOut} ({booking.propertyTimeZone})</p>
      <p>{booking.roomQuantity} room(s) · {booking.adults} adult(s) · {booking.children} child(ren)</p>
      <p>{booking.customerEmail} · {booking.customerPhone} · {booking.membershipTier}</p>
      <p>Paid {booking.totalPaid.currency} {Number(booking.totalPaid.amount).toFixed(2)} · {booking.paymentReference}</p>
      <p role="status">{booking.bookingStatus}</p>
      {['cancelled', 'past'].includes(state?.tab) && <div>
        {confirmArchive
          ? <><p>Archive this booking and keep its payment history?</p>
              <button disabled={busy} onClick={archive}>Archive booking</button>
              <button disabled={busy} onClick={() => setConfirmArchive(false)}>Keep in lists</button></>
          : <button onClick={() => setConfirmArchive(true)}>Archive</button>}
      </div>}
      {booking.returnPayoutStatus && <p>Return payout: {booking.returnPayoutStatus}</p>}
      {booking.bookingStatus === 'PENDING_RECEPTIONIST' && <div>
        <button disabled={busy} onClick={() => decide('APPROVE')}>Approve booking</button>
        {confirmDecline
          ? <><p>Decline this booking and return the full payment?</p>
              <button disabled={busy} onClick={() => decide('DECLINE')}>Confirm decline</button>
              <button disabled={busy} onClick={() => setConfirmDecline(false)}>Keep pending</button></>
          : <button disabled={busy} onClick={() => setConfirmDecline(true)}>Decline</button>}
      </div>}
      {booking.bookingStatus === 'CONFIRMED' && beforeCheckIn(booking) && <div>
        {confirmCancel
          ? <><p>Cancel this booking and return the full payment?</p>
              <button disabled={busy} onClick={() => decide('CANCEL')}>Cancel and refund</button>
              <button disabled={busy} onClick={() => setConfirmCancel(false)}>Keep booking</button></>
          : <button disabled={busy} onClick={() => setConfirmCancel(true)}>Cancel booking</button>}
      </div>}
      {booking.bookingStatus === 'CONFIRMED' && !beforeCheckIn(booking) &&
        <p>Approved bookings can only be cancelled before check-in.</p>}
    </>}
  </section>
}
