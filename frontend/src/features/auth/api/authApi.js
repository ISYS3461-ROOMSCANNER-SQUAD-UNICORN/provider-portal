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

let accessToken = null
let expiresAt = 0

export function login(identifier, password) {
  return request('/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ identifier, password }),
  }).then(response => {
    accessToken = response.accessToken
    expiresAt = Date.now() + response.expiresIn * 1000
    return response
  })
}

export function getAccessToken() {
  if (!accessToken || Date.now() >= expiresAt) {
    accessToken = null
    expiresAt = 0
  }
  return accessToken
}

export function clearAccessToken() {
  accessToken = null
  expiresAt = 0
}
