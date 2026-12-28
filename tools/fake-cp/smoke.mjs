import assert from 'node:assert/strict'
import { execFileSync } from 'node:child_process'
import { fixture } from './server.mjs'

execFileSync('docker', ['compose', 'exec', '-T', 'backend', 'sh', '-c',
  'test "$CP_MOCK_ENABLED" = true && test "$CP_MOCK_BASE_URL" = http://cp-mock:8091/partner/v1'])
const token = execFileSync('docker', ['compose', '--profile', 'fake-cp', 'exec', '-T', 'cp-mock', 'node', 'token.mjs'], { encoding: 'utf8' }).trim()
function call(method, path, input) {
  const args = ['compose', 'exec', '-T', 'backend', 'curl', '--fail-with-body', '--silent', '--show-error',
    '--max-time', '10', '-X', method, '-H', `Authorization: Bearer ${token}`,
    'http://cp-mock:8091/partner/v1' + path]
  if (input !== undefined) args.push('-H', 'Content-Type: application/json', '--data-binary', JSON.stringify(input))
  return JSON.parse(execFileSync('docker', args, { encoding: 'utf8' }))
}
assert.deepEqual(call('GET', '/providers/provider-12/ratings'), await fixture('ratings'))
assert.deepEqual(call('POST', '/rating-summaries/batch', await fixture('rating-batch-request')), await fixture('rating-batch'))
for (const name of ['booking-outcome', 'payout-outcome']) {
  const event = await fixture(name)
  const expected = { accepted: true, eventId: event.eventId }
  assert.deepEqual(call('POST', '/booking-outcomes', event), expected)
  assert.deepEqual(call('POST', '/booking-outcomes', event), expected)
}
// With DEV_PROVIDER_ID set, also check that PP itself calls the fake with its own signed pass.
const devProvider = execFileSync('docker', ['compose', 'exec', '-T', 'backend', 'sh', '-c', 'printf %s "$DEV_PROVIDER_ID"'], { encoding: 'utf8' })
if (devProvider === 'provider-12') {
  const own = path => JSON.parse(execFileSync('docker', ['compose', 'exec', '-T', 'backend', 'curl', '--fail-with-body',
    '--silent', '--show-error', '--max-time', '10', 'http://127.0.0.1:8080/api/v1' + path], { encoding: 'utf8' }))
  const { overall, subcategories, presetFeedback, comments } = await fixture('ratings')
  const statistics = own('/ratings')
  assert.deepEqual({ overall: statistics.overall, subcategories: statistics.subcategories,
    presetFeedback: statistics.presetFeedback }, { overall, subcategories, presetFeedback })
  assert.deepEqual(own('/ratings/comments').comments, comments)
  console.log('PASS: rating statistics and comments through the PP backend, signed with its own key.')
}
console.log('PASS: backend-container HTTP access to fake CP, contract ratings, booking and booking-less payout acknowledgments, duplicate delivery.')
