import { clearSession, getAccessToken } from './session.js'

const API_BASE = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/$/, '')

export class HttpError extends Error {
  constructor(status, message, code, details = []) {
    super(message)
    this.name = 'HttpError'
    this.status = status
    this.code = code
    this.details = details
  }
}

export async function request(path, { baseUrl = API_BASE, signal, headers, ...options } = {}) {
  const token = getAccessToken()
  const response = await fetch(`${baseUrl}${path}`, {
    ...options, signal,
    headers: { Accept: 'application/json', ...(token && { Authorization: `Bearer ${token}` }), ...headers },
  })
  if (!response.ok) {
    // The server no longer accepts this login, so the app shows the login page.
    if (response.status === 401 && token) clearSession()
    const error = await response.json().catch(() => ({}))
    throw new HttpError(response.status,
      error.message || error.detail || error.title || `Request failed (${response.status})`,
      error.code, Array.isArray(error.details) ? error.details : [])
  }
  if (response.status === 204) return null
  const body = await response.text()
  return body ? JSON.parse(body) : null
}

/** Saves a form: the server only accepts changes that carry a fresh form token. */
export async function save(path, method, body) {
  const { header, token } = await request('/bookings/form-token')
  return request(path, {
    method,
    headers: { 'Content-Type': 'application/json', [header]: token },
    body: JSON.stringify(body),
  })
}
