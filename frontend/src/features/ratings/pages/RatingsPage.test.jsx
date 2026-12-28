import { fireEvent, render, screen, within } from '@testing-library/react'
import { describe, expect, it, vi } from 'vitest'
import RatingsPage from './RatingsPage.jsx'

const statistics = {
  reviewCount: 20, savedAt: '2026-12-23T03:42:00Z',
  overall: { average: 4.5, ratingCount: 20 },
  subcategories: {
    service: { average: 4, ratingCount: 20 }, friendliness: { average: 4.6, ratingCount: 20 },
    room: { average: null, ratingCount: 0 },
  },
  presetFeedback: [
    { subcategory: 'service', optionId: 's1', starGroup: '4-5', label: 'Check-in was quick', count: 6, percentage: 60 },
    { subcategory: 'service', optionId: 's2', starGroup: '1-2', label: 'Slow response', count: 0, percentage: null },
  ],
}
const comment = (id) => ({ reviewId: id, overallScore: 5, comment: `Comment ${id}`, reviewerDisplayName: 'du***' })
const reply = (body, status = 200) => new Response(JSON.stringify(body), { status })

/** Each argument answers one kind of request; a function gets the URL. */
function backend(ratings, comments = () => reply({ comments: [comment('1')], nextCursor: null })) {
  const fetch = vi.fn(async (url) => (url.includes('/comments') ? comments(url) : ratings(url)))
  vi.stubGlobal('fetch', fetch)
  return fetch
}

describe('ratings page', () => {
  it('shows the averages from Customer Portal, with a dash when there is no data', async () => {
    backend(() => reply(statistics))
    render(<RatingsPage />)
    expect(screen.getByRole('status', { name: 'Loading ratings' })).toBeInTheDocument()
    expect(await screen.findByRole('region', { name: 'Overall rating' })).toHaveTextContent('4.5out of 5 · 20 reviews')
    expect(screen.getByRole('region', { name: 'Service rating' })).toHaveTextContent('4.0 / 5')
    expect(screen.getByRole('region', { name: 'Room rating' })).toHaveTextContent('— / 5No ratings yet')
    expect(await screen.findByText('Comment 1')).toBeInTheDocument()
  })

  it('switches the percentages by star group', async () => {
    backend(() => reply(statistics))
    render(<RatingsPage />)
    const service = await screen.findByRole('region', { name: 'Service feedback' })
    expect(service).toHaveTextContent('Check-in was quick6 · 60%')
    expect(service).not.toHaveTextContent('Slow response')
    fireEvent.click(screen.getByRole('button', { name: '1–2 stars' }))
    expect(service).toHaveTextContent('Slow response0 · —')
    expect(service).not.toHaveTextContent('Check-in was quick')
  })

  it('pages through comments and back', async () => {
    const fetch = backend(() => reply(statistics), (url) => (url.includes('cursor=a%2Bb')
      ? reply({ comments: [comment('2')], nextCursor: null })
      : reply({ comments: [comment('1')], nextCursor: 'a+b' })))
    render(<RatingsPage />)
    await screen.findByText('Comment 1')
    fireEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(await screen.findByText('Comment 2')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()
    fireEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByText('Comment 1')).toBeInTheDocument()
    expect(fetch).toHaveBeenLastCalledWith('/api/v1/ratings/comments', expect.anything())
  })

  it('says there are no reviews yet', async () => {
    const fetch = backend(() => reply({ ...statistics, reviewCount: 0 }))
    render(<RatingsPage />)
    expect(await screen.findByRole('heading', { name: 'No reviews yet' })).toBeInTheDocument()
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('explains when Customer Portal is down and recovers on Try again', async () => {
    backend(() => reply({ detail: 'down' }, 503))
    render(<RatingsPage />)
    expect(await screen.findByRole('alert')).toHaveTextContent("Customer Portal isn't responding right now")
    expect(screen.queryByText('No reviews yet')).not.toBeInTheDocument()
    backend(() => reply(statistics))
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Comment 1')).toBeInTheDocument()
  })

  it('keeps showing the saved figures when Customer Portal is down', async () => {
    backend(() => reply(statistics), () => reply({ detail: 'down' }, 503))
    render(<RatingsPage />)
    expect(await screen.findByText(/Showing ratings saved at/)).toBeInTheDocument()
    expect(screen.getByRole('region', { name: 'Overall rating' })).toHaveTextContent('4.5')
    const comments = screen.getByRole('region', { name: 'Comments' })
    expect(within(comments).getByRole('button', { name: 'Try again' })).toBeInTheDocument()
  })
})
