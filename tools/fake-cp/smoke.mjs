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

// A new hotel registers, opens the emailed link, logs in and sees its ratings. PP signs its own call to the fake.
function fromBackend(url, { input, loginToken } = {}) {
  const args = ['compose', 'exec', '-T', 'backend', 'curl', '--fail-with-body', '--silent', '--show-error', '--max-time', '10', url]
  if (loginToken) args.push('-H', `Authorization: Bearer ${loginToken}`)
  if (input) args.push('-H', 'Content-Type: application/json', '--data-binary', JSON.stringify(input))
  const reply = execFileSync('docker', args, { encoding: 'utf8' })
  return reply && JSON.parse(reply)
}
const portal = 'http://127.0.0.1:8080/api/v1'
const mail = 'http://mailpit:8025/api/v1'
const email = `smoke-${Date.now()}@example.com`
const password = 'Smoke-test-1'
fromBackend(`${portal}/accounts/registrations`, { input: { email, password, repeatPassword: password,
  phone: `+1212${2000000 + Date.now() % 7000000}`, countryOfResidence: 'US', companyName: 'Smoke Test Hotel', address: '1 Main St' } })
const [message] = fromBackend(`${mail}/search?query=to:${email}`).messages
const [, activation] = /activate\?token=([\w-]+)/.exec(fromBackend(`${mail}/message/${message.ID}`).Text)
fromBackend(`${portal}/accounts/activations`, { input: { token: activation } })
const { accessToken } = fromBackend(`${portal}/auth/login`, { input: { identifier: email, password } })
const { overall, subcategories, presetFeedback, comments } = await fixture('ratings')
const statistics = fromBackend(`${portal}/ratings`, { loginToken: accessToken })
assert.deepEqual({ overall: statistics.overall, subcategories: statistics.subcategories,
  presetFeedback: statistics.presetFeedback }, { overall, subcategories, presetFeedback })
assert.deepEqual(fromBackend(`${portal}/ratings/comments`, { loginToken: accessToken }).comments, comments)
console.log('PASS: register, activate, log in, then ratings through the PP backend, signed with its own key.')
console.log('PASS: backend-container HTTP access to fake CP, contract ratings, booking and booking-less payout acknowledgments, duplicate delivery.')
