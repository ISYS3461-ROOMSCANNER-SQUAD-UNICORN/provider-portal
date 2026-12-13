const API_BASE = (import.meta.env.VITE_API_BASE_URL || '/api/v1').replace(/\/$/, '')

export class HttpError extends Error {
  constructor(status, message, code) {
    super(message)
    this.name = 'HttpError'
    this.status = status
    this.code = code
  }
}

export async function request(path, { baseUrl = API_BASE, signal, headers, ...options } = {}) {
  const response = await fetch(`${baseUrl}${path}`, {
    ...options, signal,
    headers: { Accept: 'application/json', ...headers },
  })
  if (!response.ok) {
    const error = await response.json().catch(() => ({}))
    throw new HttpError(response.status,
      error.message || error.detail || error.title || `Request failed (${response.status})`,
      error.code)
  }
  if (response.status === 204) return null
  return response.json()
}
