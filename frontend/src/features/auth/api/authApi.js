import { request } from '../../../shared/api/client.js'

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
