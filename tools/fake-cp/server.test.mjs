import { afterEach, beforeEach, test } from 'node:test'
import assert from 'node:assert/strict'
import { generateKeyPairSync } from 'node:crypto'
import { mkdtemp, rm } from 'node:fs/promises'
import { tmpdir } from 'node:os'
import { join } from 'node:path'
import { spawnSync } from 'node:child_process'
import { fileURLToPath } from 'node:url'
import { createFakeCp, fixture } from './server.mjs'
import { OutcomeStore } from './outcomes.mjs'
import { ppPublicKey, serviceToken } from './auth.mjs'

const keys = generateKeyPairSync('rsa', { modulusLength: 2048 })
const foreignKeys = generateKeyPairSync('rsa', { modulusLength: 2048 })
let directory, store, server, base

beforeEach(async () => {
  directory = await mkdtemp(join(tmpdir(), 'fake-cp-test-'))
  store = await OutcomeStore.open(join(directory, 'outcomes.json'))
  server = await createFakeCp({ publicKey: keys.publicKey, store })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  base = `http://127.0.0.1:${server.address().port}`
})
afterEach(async () => {
  if (server) { server.closeAllConnections(); await new Promise(resolve => server.close(resolve)) }
  if (directory) await rm(directory, { recursive: true, force: true })
})

async function request(path, { method = 'GET', input, token = serviceToken(keys.privateKey), raw } = {}) {
  const response = await fetch(base + path, { method, headers: {
    ...(token && { Authorization: `Bearer ${token}` }), ...(input !== undefined || raw !== undefined ? { 'Content-Type': 'application/json' } : {})
  }, body: raw ?? (input !== undefined ? JSON.stringify(input) : undefined) })
  return { status: response.status, body: await response.json() }
}
const ratingsPath = '/partner/v1/providers/provider-12/ratings'
const outcomesPath = '/partner/v1/booking-outcomes'
const batchPath = '/partner/v1/rating-summaries/batch'

test('RATING-01 matches the contract example exactly, including authoritative counts', async () => {
  const response = await request(ratingsPath)
  assert.equal(response.status, 200)
  assert.deepEqual(response.body, await fixture('ratings'))
})

test('RATING-01 honors include flags and preserves nullable fields', async () => {
  const response = await request(ratingsPath + '?includeComments=false&includeSubcategories=false&includePresetFeedback=false')
  assert.equal(response.status, 200)
  assert.deepEqual(response.body.comments, [])
  assert.equal(response.body.subcategories, null)
  assert.deepEqual(response.body.presetFeedback, [])
  assert.equal(response.body.nextCursor, null)
})

test('RATING-01 gives any other hotel the example reviews under its own ID', async () => {
  const id = '0d3c1f0e-5d0a-4c53-9a64-0f5a1f6c2b11'
  const { body } = await request(`/partner/v1/providers/${id}/ratings`)
  assert.deepEqual(body, { ...await fixture('ratings'), providerId: id })
})

test('RATING-01 returns null averages/percentages and zero counts for providers without reviews', async () => {
  const { status, body } = await request('/partner/v1/providers/provider-13/ratings')
  assert.equal(status, 200)
  assert.equal(body.providerId, 'provider-13')
  assert.equal(body.reviewCount, 0)
  assert.deepEqual(body.overall, { average: null, ratingCount: 0 })
  assert(body.presetFeedback.every(option => option.count === 0 && option.percentage === null))
  assert.deepEqual(body.comments, [])
})

test('RATING-01 validates limit, flags and cursor with contract error envelopes', async () => {
  for (const query of ['limit=0', 'limit=51', 'limit=bad', 'limit=1.5', 'includeComments=yes', 'cursor=bad']) {
    const result = await request(ratingsPath + '?' + query)
    assert.equal(result.status, 400, query)
    assert.equal(result.body.code, 'VALIDATION_FAILED')
    assert.equal(typeof result.body.correlationId, 'string')
    assert.equal(result.body.details.length, 1)
  }
})

test('RATING-01 comments paginate without changing the aggregate figures', async () => {
  const ratings = await fixture('ratings')
  ratings.comments.push({ ...ratings.comments[0], reviewId: 'review-12', comment: 'Second comment' })
  server.closeAllConnections(); await new Promise(resolve => server.close(resolve))
  server = await createFakeCp({ publicKey: keys.publicKey, store, ratings })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  base = `http://127.0.0.1:${server.address().port}`
  const first = await request(ratingsPath + '?limit=1')
  const second = await request(ratingsPath + '?limit=1&cursor=' + first.body.nextCursor)
  assert.equal(first.body.comments[0].reviewId, 'review-11')
  assert.equal(second.body.comments[0].reviewId, 'review-12')
  assert.equal(second.body.nextCursor, null)
  assert.deepEqual(second.body.overall, ratings.overall)
})

test('RATING-02 request and response match the contract examples exactly', async () => {
  const result = await request(batchPath, { method: 'POST', input: await fixture('rating-batch-request') })
  assert.equal(result.status, 200)
  assert.deepEqual(result.body, await fixture('rating-batch'))
})

test('RATING-02 rejects empty, duplicate, oversized and malformed provider lists', async () => {
  for (const input of [{}, null, { providerIds: [] }, { providerIds: ['x', 'x'] }, { providerIds: [''] },
    { providerIds: [123] }, { providerIds: Array.from({ length: 51 }, (_, i) => `p-${i}`) }]) {
    const result = await request(batchPath, { method: 'POST', input })
    assert.equal(result.status, 400)
    assert.equal(result.body.details[0].field, 'providerIds')
  }
  const maximum = await request(batchPath, { method: 'POST', input: { providerIds: Array.from({ length: 50 }, (_, i) => `p-${i}`) } })
  assert.equal(maximum.status, 200)
  assert.equal(maximum.body.summaries.length, 50)
})

test('BOOK-04 accepts both contract examples and keeps their separate identities', async () => {
  const booking = await fixture('booking-outcome')
  const payout = await fixture('payout-outcome')
  const result = await request(outcomesPath, { method: 'POST', input: booking })
  assert.equal(result.status, 200)
  assert.deepEqual(result.body, await fixture('booking-ack'))
  assert.equal((await request(outcomesPath, { method: 'POST', input: payout })).status, 200)
  const saved = store.snapshot()
  assert.deepEqual(saved.bookings[booking.booking.bookingId], booking.booking)
  assert.deepEqual(saved.returnPayouts[payout.returnPayout.paymentReference], payout.returnPayout)
})

test('BOOK-04 duplicates acknowledge without applying a changed duplicate payload', async () => {
  const event = await fixture('booking-outcome')
  await request(outcomesPath, { method: 'POST', input: event })
  const changed = structuredClone(event)
  changed.booking.version = 99
  changed.booking.providerName = 'Duplicate must not overwrite the original'
  const result = await request(outcomesPath, { method: 'POST', input: changed })
  assert.deepEqual(result.body, { accepted: true, eventId: event.eventId })
  assert.equal(store.snapshot().eventIds.length, 1)
  assert.equal(store.snapshot().bookings[event.booking.bookingId].version, 3)
})

test('BOOK-04 orders booking notices by version, not updatedAt', async () => {
  const newer = await fixture('booking-outcome')
  const older = structuredClone(newer)
  older.eventId = 'older-notice'
  older.booking.version = 2
  older.booking.updatedAt = '2026-12-30T12:00:00Z'
  await request(outcomesPath, { method: 'POST', input: newer })
  assert.equal((await request(outcomesPath, { method: 'POST', input: older })).status, 200)
  assert.equal(store.snapshot().bookings[newer.booking.bookingId].version, 3)
})

test('BOOK-04 payout versions continue across attempts for the same payment', async () => {
  const newer = await fixture('payout-outcome')
  newer.returnPayout.returnPayoutReference = 'CA-return-attempt-2'
  newer.returnPayout.version = 4
  const older = await fixture('payout-outcome')
  older.eventId = 'old-attempt'
  await request(outcomesPath, { method: 'POST', input: newer })
  await request(outcomesPath, { method: 'POST', input: older })
  const saved = store.snapshot().returnPayouts[newer.returnPayout.paymentReference]
  assert.equal(saved.version, 4)
  assert.equal(saved.returnPayoutReference, 'CA-return-attempt-2')
})

test('BOOK-04 can acknowledge confirmation and cancellation event types', async () => {
  for (const [eventType, bookingStatus] of [['BOOKING_CONFIRMED', 'CONFIRMED'], ['BOOKING_CANCELLED', 'CANCELLED']]) {
    const event = await fixture('booking-outcome')
    event.eventId = eventType
    event.eventType = eventType
    event.booking.bookingStatus = bookingStatus
    if (bookingStatus === 'CONFIRMED') {
      event.booking.cancelledBy = null
      event.booking.returnPayoutStatus = null
      event.booking.returnPayoutReference = null
      event.booking.failureCause = null
    }
    assert.equal((await request(outcomesPath, { method: 'POST', input: event })).status, 200)
  }
})

test('BOOK-04 rejects missing fields, wrong payment status, versions and payload shapes', async () => {
  const original = await fixture('booking-outcome')
  const changes = [e => { delete e.returnPayout }, e => { delete e.booking.customerEmail },
    e => { e.booking.paymentStatus = 'PENDING' }, e => { e.booking.version = 0 },
    e => { e.booking.totalPaid = { amount: 1.234, currency: 'USD' } },
    e => { e.booking.checkOut = e.booking.checkIn }, e => { e.eventType = 'BOOKING_CONFIRMED' },
    e => { e.returnPayout = {} }, e => { e.occurredAt = 'not-a-date' }]
  for (const change of changes) {
    const event = structuredClone(original); change(event)
    const result = await request(outcomesPath, { method: 'POST', input: event })
    assert.equal(result.status, 400)
    assert.equal(result.body.code, 'VALIDATION_FAILED')
  }
  assert.equal(store.snapshot().eventIds.length, 0)
})

test('BOOK-04 persistence survives restart and concurrent deliveries', async () => {
  const original = await fixture('booking-outcome')
  const events = Array.from({ length: 10 }, (_, i) => ({ ...structuredClone(original), eventId: `parallel-${i}` }))
  const responses = await Promise.all(events.map(input => request(outcomesPath, { method: 'POST', input })))
  assert(responses.every(r => r.status === 200))
  const reopened = await OutcomeStore.open(join(directory, 'outcomes.json'))
  assert.equal(reopened.snapshot().eventIds.length, 10)
  await reopened.accept(events[0])
  assert.equal(reopened.snapshot().eventIds.length, 10)
})

test('partner endpoints reject missing, expired, tampered and wrong-identity JWTs', async () => {
  for (const token of [null, 'not-a-token', serviceToken(keys.privateKey, { exp: 1 }),
    serviceToken(foreignKeys.privateKey), serviceToken(keys.privateKey, { iss: 'CP_SERVICE' }),
    serviceToken(keys.privateKey, { aud: 'PP_SERVICE' })]) {
    const result = await request(ratingsPath, { token })
    assert.equal(result.status, 401)
    assert.equal(result.body.code, 'UNAUTHORIZED')
  }
  assert.equal((await request(ratingsPath, { token: serviceToken(keys.privateKey, { scope: 'OTHER' }) })).status, 403)
})

test('accepts passes signed with the key the PP backend is configured with', async () => {
  const ppKeys = generateKeyPairSync('rsa', { modulusLength: 2048 })
  server.closeAllConnections(); await new Promise(resolve => server.close(resolve))
  const ppKey = ppPublicKey(ppKeys.publicKey.export({ type: 'spki', format: 'der' }).toString('base64'))
  server = await createFakeCp({ publicKey: keys.publicKey, ppKey, store })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  base = `http://127.0.0.1:${server.address().port}`
  assert.equal((await request(ratingsPath, { token: serviceToken(ppKeys.privateKey) })).status, 200)
  assert.equal((await request(ratingsPath)).status, 200)
  assert.equal((await request(ratingsPath, { token: serviceToken(foreignKeys.privateKey) })).status, 401)
})

test('malformed JSON returns a contract error instead of crashing', async () => {
  const result = await request(outcomesPath, { method: 'POST', raw: '{broken' })
  assert.equal(result.status, 400)
  assert.equal(result.body.code, 'VALIDATION_FAILED')
  assert.equal((await request(ratingsPath)).status, 200)
})

test('fake CP refuses startup unless the explicit development switch is true', () => {
  const result = spawnSync(process.execPath, [fileURLToPath(new URL('./server.mjs', import.meta.url))], {
    env: { ...process.env, CP_MOCK_ENABLED: 'false' }, encoding: 'utf8', timeout: 5000
  })
  assert.equal(result.status, 1)
  assert.match(result.stderr, /Fake CP is disabled/)
})

test('BOOK-04 does not acknowledge when persistence fails', async () => {
  server.closeAllConnections(); await new Promise(resolve => server.close(resolve))
  server = await createFakeCp({ publicKey: keys.publicKey, store: {
    accept: async () => { throw Object.assign(new Error('simulated storage failure'), { code: 'EACCES' }) }
  } })
  await new Promise(resolve => server.listen(0, '127.0.0.1', resolve))
  base = `http://127.0.0.1:${server.address().port}`
  const response = await request(outcomesPath, { method: 'POST', input: await fixture('booking-outcome') })
  assert.equal(response.status, 500)
  assert.equal(response.body.accepted, undefined)
  assert.equal(store.snapshot().eventIds.length, 0)
})
