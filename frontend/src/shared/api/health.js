import { request } from './client.js'

export function getBackendHealth(signal) {
  return request('/actuator/health', { baseUrl: '', signal })
}
