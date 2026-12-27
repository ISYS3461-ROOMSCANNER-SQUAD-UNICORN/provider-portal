import { describe, expect, it, vi } from 'vitest'
import { HttpError, request } from './client.js'

describe('API client', () => {
  it('preserves the configured API prefix and cancellation signal', async () => {
    const controller = new AbortController()
    const fetch = vi.fn().mockResolvedValue(new Response('[{"code":"CA"}]', { status: 200 }))
    vi.stubGlobal('fetch', fetch)
    await expect(request('/reference/countries', { signal: controller.signal })).resolves.toEqual([{ code: 'CA' }])
    expect(fetch).toHaveBeenCalledWith('/api/v1/reference/countries', expect.objectContaining({ signal: controller.signal }))
  })
  it('handles JSON and non-JSON failure replies without hiding the HTTP status', async () => {
    vi.stubGlobal('fetch', vi.fn()
      .mockResolvedValueOnce(new Response('{"detail":"Service unavailable"}', { status: 503 }))
      .mockResolvedValueOnce(new Response('<html>proxy failure</html>', { status: 502 })))
    await expect(request('/reference/countries')).rejects.toMatchObject({ status: 503, message: 'Service unavailable' })
    await expect(request('/reference/countries')).rejects.toBeInstanceOf(HttpError)
  })
  it('accepts successful replies with an empty body', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response('', { status: 202 })))
    await expect(request('/accounts/registrations', { method: 'POST' })).resolves.toBeNull()
  })
})
