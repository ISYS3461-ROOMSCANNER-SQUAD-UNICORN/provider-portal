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
    // A late reply to an older login must not end a new one.
    if (response.status === 401 && token && token === getAccessToken()) clearSession()
    const error = await response.json().catch(() => ({}))
    throw new HttpError(response.status,
      error.message || error.detail || error.title || `Request failed (${response.status})`,
      error.code, Array.isArray(error.details) ? error.details : [])
  }
  if (response.status === 204) return null
  const body = await response.text()
  return body ? JSON.parse(body) : null
}

/** Saves a form. */
export function save(path, method, body) {
  return request(path, {
    method,
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body),
  })
}
