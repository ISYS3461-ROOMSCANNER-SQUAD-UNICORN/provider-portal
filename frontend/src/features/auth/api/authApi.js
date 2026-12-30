import { request } from '../../../shared/api/client.js'
import { setSession } from '../../../shared/api/session.js'

export function registerAccount(account) {
  return request('/accounts/registrations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(account),
  })
}

export function activateAccount(activation) {
  return request('/accounts/activations', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(activation),
  })
}

export function resendActivation(target) {
  return request('/accounts/activation-resends', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(target),
  })
}

export async function login(identifier, password) {
  const { accessToken, expiresIn } = await request('/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ identifier, password }),
  })
  setSession(accessToken, expiresIn)
}
