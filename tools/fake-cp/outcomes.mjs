import { mkdir, open, readFile, rename, unlink } from 'node:fs/promises'
import { dirname } from 'node:path'
import { randomUUID } from 'node:crypto'

/** Persist acknowledgment before replying. One queue prevents concurrent notices losing updates. */
export class OutcomeStore {
  #state
  #queue = Promise.resolve()

  static async open(file) {
    await mkdir(dirname(file), { recursive: true, mode: 0o700 })
    let state = { eventIds: [], bookings: {}, returnPayouts: {} }
    try {
      state = JSON.parse(await readFile(file, 'utf8'))
      if (!Array.isArray(state.eventIds) || !state.bookings || !state.returnPayouts) throw new Error('Invalid mock outcome store')
    } catch (error) {
      if (error.code !== 'ENOENT') throw error
    }
    return new OutcomeStore(file, state)
  }

  constructor(file, state) { this.file = file; this.#state = state }

  snapshot() { return structuredClone(this.#state) }

  accept(event) {
    const result = this.#queue.then(async () => {
      if (this.#state.eventIds.includes(event.eventId)) return { accepted: true, eventId: event.eventId }
      const next = this.snapshot()
      next.eventIds.push(event.eventId)
      const collection = event.booking ? 'bookings' : 'returnPayouts'
      const value = event.booking || event.returnPayout
      const key = event.booking ? value.bookingId : value.paymentReference
      const previous = Object.hasOwn(next[collection], key) ? next[collection][key] : null
      if (!previous || value.version > previous.version) {
        next[collection] = { ...next[collection], [key]: value }
      }
      const temporary = `${this.file}.${randomUUID()}.tmp`
      try {
        const handle = await open(temporary, 'wx', 0o600)
        try { await handle.writeFile(JSON.stringify(next)); await handle.sync() } finally { await handle.close() }
        await rename(temporary, this.file)
        this.#state = next
      } finally {
        await unlink(temporary).catch(error => { if (error.code !== 'ENOENT') throw error })
      }
      return { accepted: true, eventId: event.eventId }
    })
    this.#queue = result.catch(() => {})
    return result
  }
}
