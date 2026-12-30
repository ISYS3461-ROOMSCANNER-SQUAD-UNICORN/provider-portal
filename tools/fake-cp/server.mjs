import { createServer } from 'node:http'
import { readFile } from 'node:fs/promises'
import { randomUUID } from 'node:crypto'
import { join } from 'node:path'
import { pathToFileURL } from 'node:url'
import { authenticate, developmentKeys, ppPublicKey } from './auth.mjs'
import { OutcomeStore } from './outcomes.mjs'
import { validateOutcome } from './validation.mjs'

export async function fixture(name) {
  return JSON.parse(await readFile(new URL(`./fixtures/${name}.json`, import.meta.url), 'utf8'))
}

function respond(response, status, body) {
  response.writeHead(status, { 'Content-Type': 'application/json', 'Cache-Control': 'no-store' })
  response.end(JSON.stringify(body))
}

function failure(response, status, code, message, details) {
  respond(response, status, { code, message, correlationId: randomUUID(), ...(details && { details }) })
}

async function body(request) {
  if (request.headers['content-type']?.split(';')[0].trim() !== 'application/json') {
    throw Object.assign(new Error('Content-Type must be application/json'), { status: 415 })
  }
  let size = 0
  const chunks = []
  for await (const chunk of request) {
    size += chunk.length
    if (size > 1_048_576) throw Object.assign(new Error('JSON body is too large'), { status: 413 })
    chunks.push(chunk)
  }
  try { return JSON.parse(Buffer.concat(chunks).toString('utf8')) }
  catch { throw Object.assign(new Error('Body must contain valid JSON'), { status: 400 }) }
}

/** Every other provider gets the example reviews, so any hotel that logs in has some to show. */
const NO_REVIEWS = 'provider-13'

export async function createFakeCp({ publicKey, ppKey, store, ratings }) {
  ratings ??= await fixture('ratings')
  const trustedKeys = ppKey ? [publicKey, ppKey] : [publicKey]
  return createServer(async (request, response) => {
    try {
      const url = new URL(request.url, 'http://fake-cp')
      if (url.pathname === '/healthz' && request.method === 'GET') return respond(response, 200, { status: 'UP', mode: 'fake-cp' })
      const authorized = authenticate(request.headers.authorization, trustedKeys)
      if (authorized !== 200) return failure(response, authorized, authorized === 401 ? 'UNAUTHORIZED' : 'FORBIDDEN',
        authorized === 401 ? 'A valid PP service token is required.' : 'PP_SERVICE permission is required.')

      const match = /^\/partner\/v1\/providers\/([^/]+)\/ratings$/.exec(url.pathname)
      if (match && request.method === 'GET') {
        const query = url.searchParams
        const errors = []
        const limitText = query.get('limit') ?? '20'
        const limit = Number(limitText)
        if (!/^\d+$/.test(limitText) || !Number.isInteger(limit) || limit < 1 || limit > 50) errors.push({ field: 'limit', message: 'must be between 1 and 50' })
        for (const key of ['includeComments', 'includeSubcategories', 'includePresetFeedback']) {
          if (query.has(key) && !['true', 'false'].includes(query.get(key))) errors.push({ field: key, message: 'must be true or false' })
        }
        const cursor = query.get('cursor')
        let offset = 0
        if (cursor !== null) {
          const decoded = Buffer.from(cursor, 'base64url').toString('utf8')
          if (!/^comments:\d+$/.test(decoded) || Buffer.from(decoded).toString('base64url') !== cursor) errors.push({ field: 'cursor', message: 'must be a cursor from the previous response' })
          else offset = Number(decoded.slice(9))
          if (!Number.isSafeInteger(offset)) errors.push({ field: 'cursor', message: 'must be a valid comments cursor' })
        }
        if (errors.length) return failure(response, 400, 'VALIDATION_FAILED', 'Request validation failed', errors)
        let providerId
        try { providerId = decodeURIComponent(match[1]) }
        catch { return failure(response, 400, 'VALIDATION_FAILED', 'Request validation failed', [{ field: 'providerId', message: 'must use valid URL encoding' }]) }
        const result = structuredClone(ratings)
        if (providerId === NO_REVIEWS) {
          result.reviewCount = 0
          result.overall = { average: null, ratingCount: 0 }
          result.subcategories = Object.fromEntries(['service', 'friendliness', 'room'].map(key => [key, { average: null, ratingCount: 0 }]))
          result.presetFeedback = result.presetFeedback.map(option => ({ ...option, count: 0, percentage: null }))
          result.comments = []
        }
        result.providerId = providerId
        const comments = result.comments
        const includeComments = query.get('includeComments') !== 'false'
        result.comments = includeComments ? comments.slice(offset, offset + limit) : []
        result.nextCursor = includeComments && offset + limit < comments.length
          ? Buffer.from(`comments:${offset + limit}`).toString('base64url') : null
        if (query.get('includeSubcategories') === 'false') result.subcategories = null
        if (query.get('includePresetFeedback') === 'false') result.presetFeedback = []
        return respond(response, 200, result)
      }
      if (url.pathname === '/partner/v1/rating-summaries/batch' && request.method === 'POST') {
        const input = await body(request)
        const ids = input?.providerIds
        if (!Array.isArray(ids) || ids.length < 1 || ids.length > 50 || ids.some(id => typeof id !== 'string' || !id.trim()) || new Set(ids).size !== ids.length) {
          return failure(response, 400, 'VALIDATION_FAILED', 'Request validation failed', [
            { field: 'providerIds', message: 'must contain between 1 and 50 different provider IDs' }])
        }
        return respond(response, 200, { summaries: ids.map(providerId => ({ providerId,
          overallRating: providerId === NO_REVIEWS ? null : ratings.overall.average,
          reviewCount: providerId === NO_REVIEWS ? 0 : ratings.reviewCount })) })
      }
      if (url.pathname === '/partner/v1/booking-outcomes' && request.method === 'POST') {
        const event = await body(request)
        const errors = validateOutcome(event)
        if (errors.length) return failure(response, 400, 'VALIDATION_FAILED', 'Request validation failed', errors)
        return respond(response, 200, await store.accept(event))
      }
      return failure(response, 404, 'NOT_FOUND', 'No fake CP endpoint matches this request.')
    } catch (error) {
      if (error.status) return failure(response, error.status, 'VALIDATION_FAILED', error.message,
        [{ field: 'body', message: error.message }])
      // Do not log payloads, credentials, or customer contact details.
      console.error('Fake CP could not process the request:', error.code || error.name)
      return failure(response, 500, 'INTERNAL_ERROR', 'Fake CP could not safely accept the request.')
    }
  })
}

if (process.argv[1] && import.meta.url === pathToFileURL(process.argv[1]).href) {
  if (process.env.CP_MOCK_ENABLED !== 'true') {
    console.error('Fake CP is disabled. Set CP_MOCK_ENABLED=true for local development only.')
    process.exitCode = 1
  } else {
    const directory = process.env.CP_MOCK_STATE_DIR || '/app/state'
    const { publicKey } = await developmentKeys(directory)
    const store = await OutcomeStore.open(join(directory, 'outcomes.json'))
    // The backend signs with its own key; token.mjs keeps using the fake's development key.
    const ppKey = process.env.PP_PUBLIC_KEY ? ppPublicKey(process.env.PP_PUBLIC_KEY) : undefined
    const server = await createFakeCp({ publicKey, ppKey, store })
    server.listen(Number(process.env.PORT || 8091), '0.0.0.0', () => console.log('Fake CP enabled for local development on port', server.address().port))
    for (const signal of ['SIGINT', 'SIGTERM']) process.on(signal, () => server.close(() => process.exit(0)))
  }
}
