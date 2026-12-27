export async function request(path, { method = 'GET', body, token } = {}) {
  const headers = {}
  if (body) headers['Content-Type'] = 'application/json'
  if (token) headers.Authorization = `Bearer ${token}`
  const response = await fetch(`/api${path}`, {
    method, headers, body: body ? JSON.stringify(body) : undefined,
  })
  if (!response.ok) {
    if (response.status === 401 && token) {
      window.dispatchEvent(new CustomEvent('krikbuzz-unauthorized', { detail: token }))
    }
    const error = await response.json().catch(() => ({}))
    const messages = {
      400: 'Check the values you entered.',
      401: 'Check your credentials or sign in again.',
      403: 'An admin account is required.',
      409: 'This action conflicts with an existing account, prediction, or over.',
      422: 'That message was blocked by moderation.',
      429: 'You can send five messages every ten seconds.',
      503: 'The service is temporarily unavailable.',
    }
    throw new Error(error.detail || error.message || messages[response.status] || `Request failed (${response.status}).`)
  }
  return response.status === 204 ? null : response.json()
}

export function predictionTarget(ball) {
  if (!ball) return { innings: 1, over: 1 }
  return ball.inningsComplete || ball.over === 5
    ? { innings: ball.innings + 1, over: 1 }
    : { innings: ball.innings, over: ball.over + 1 }
}

export function appendDelivery(feed, ball, limit = 30) {
  if (feed.length && ball.seq <= feed.at(-1).seq) return feed
  return [...feed, ball].slice(-limit)
}
