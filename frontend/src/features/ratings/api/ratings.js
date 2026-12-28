import { request } from '../../../shared/api/client.js'

export function getRatingStatistics(signal) {
  return request('/ratings', { signal })
}

export function getRatingComments(cursor, signal) {
  return request(cursor ? `/ratings/comments?cursor=${encodeURIComponent(cursor)}` : '/ratings/comments', { signal })
}
