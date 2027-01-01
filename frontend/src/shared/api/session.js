// The login token lives in memory only, so a page reload logs the user out.
let accessToken = null
let expiresAt = 0
let expiryTimer
const listeners = new Set()

export function getAccessToken() {
  return accessToken
}

export function setSession(token, expiresInSeconds) {
  clearTimeout(expiryTimer)
  accessToken = token
  expiresAt = Date.now() + expiresInSeconds * 1000
  expiryTimer = setTimeout(clearSession, expiresInSeconds * 1000)
  listeners.forEach(notify => notify())
}

export function clearSession() {
  clearTimeout(expiryTimer)
  accessToken = null
  listeners.forEach(notify => notify())
}

/** Lets React redraw when the user logs in or the token runs out. */
export function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

// Timers stop while a laptop sleeps, so check the clock when the user comes back.
document.addEventListener('visibilitychange', () => {
  if (accessToken && Date.now() >= expiresAt) clearSession()
})
