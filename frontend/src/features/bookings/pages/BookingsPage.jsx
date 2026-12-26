import { useEffect, useState } from 'react'
import { Link, useSearchParams } from 'react-router'
import { request } from '../../../shared/api/client.js'
import { updateBooking } from '../api/bookings.js'

const tabs = ['Waiting', 'Approved', 'Cancelled', 'Past', 'Archived']
const money = new Intl.NumberFormat('en-US', { style: 'currency', currency: 'USD' })

export default function BookingsPage() {
  const [params, setParams] = useSearchParams()
  const tab = tabs.find(t => t.toLowerCase() === params.get('status')) || 'Waiting'
  const [rows, setRows] = useState(null)
  const [error, setError] = useState('')
  const [attempt, setAttempt] = useState(0)
  const [confirm, setConfirm] = useState(null)
  const [busy, setBusy] = useState(false)

  useEffect(() => {
    const controller = new AbortController()
    request('/bookings', { signal: controller.signal }).then(setRows).catch(e => {
      if (!controller.signal.aborted) setError(e.message)
    })
    return () => controller.abort()
  }, [attempt])

  async function archive(id) {
    setBusy(true)
    try {
      await updateBooking(id, 'archive')
      setRows(current => current.map(r => r.booking.id === id ? { ...r, tab: 'ARCHIVED' } : r))
      setConfirm(null)
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  const visible = rows?.filter(row => row.tab === tab.toUpperCase())
  return <section className="panel">
    <h1>Bookings</h1>
    <nav aria-label="Booking status">{tabs.map(t =>
      <button key={t} aria-pressed={tab === t} onClick={() => { setParams({ status: t.toLowerCase() }); setConfirm(null) }}>
        {t}{rows && ` (${rows.filter(r => r.tab === t.toUpperCase()).length})`}
      </button>)}</nav>
    {error && <p role="alert">Couldn’t load or update bookings. {error} <button onClick={() => {
      setError(''); setRows(null); setAttempt(n => n + 1)
    }}>Try again</button></p>}
    {!rows && !error && <p role="status">Loading bookings…</p>}
    {visible?.length === 0 && <p>No bookings in {tab.toLowerCase()}.</p>}
    {visible?.length > 0 && <div style={{ overflowX: 'auto' }}><table>
      <thead><tr>{['Guest', 'Room / branch', 'Stay', 'Guests / rooms', 'Paid', 'Status', ''].map(t => <th key={t}>{t}</th>)}</tr></thead>
      <tbody>{visible.map(({ booking: b }) => <tr key={b.id}>
        <td><Link to={`/bookings/${b.id}`} state={{ tab: tab.toLowerCase() }}>{b.guest}</Link></td><td>{b.roomName} · {b.branchName}</td>
        <td>{b.checkIn} – {b.checkOut}</td><td>{b.adults + b.children} / {b.rooms}</td>
        <td>{money.format(b.paidCents / 100)}</td><td>{tab === 'Past' ? 'Completed' : tab}</td>
        <td>{['Past', 'Cancelled'].includes(tab) && <button onClick={() => setConfirm(b.id)}>Archive</button>}</td>
      </tr>)}</tbody></table></div>}
    {confirm && <div role="group" aria-label="Confirm archive">
      <p>Move this booking to the archive? Its booking and payment records will be kept.</p>
      <button disabled={busy} onClick={() => archive(confirm)}>Archive booking</button>
      <button disabled={busy} onClick={() => setConfirm(null)}>Keep in lists</button>
    </div>}
  </section>
}
