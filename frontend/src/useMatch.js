import { useEffect, useState } from 'react'
import { appendDelivery, request } from './client.js'

const cacheKey = 'krikbuzz-score'
const cursorKey = 'krikbuzz-delivery-cursor'
let cachedScore = null
try { cachedScore = JSON.parse(localStorage.getItem(cacheKey)) } catch { /* Storage may be disabled. */ }

export function useMatch() {
  const [match, setMatch] = useState(null)
  const [score, setScore] = useState(cachedScore)
  const [feed, setFeed] = useState([])
  const [commentary, setCommentary] = useState({})
  const [chat, setChat] = useState([])
  const [ranks, setRanks] = useState([])
  const [summary, setSummary] = useState(null)
  const [connection, setConnection] = useState('Connecting')
  const [error, setError] = useState('')

  useEffect(() => {
    let active = true
    let socket
    let timer
    let watchdog
    let rankTimer
    let cursor
    let attempt = 0

    const saveScore = ball => {
      setScore(current => !current || ball.seq >= current.seq ? ball : current)
      if (!cachedScore || ball.seq >= cachedScore.seq) {
        cachedScore = ball
        try { localStorage.setItem(cacheKey, JSON.stringify(ball)) } catch { /* Storage is optional. */ }
      }
    }

    function mergeChat(messages) {
      if (!active) return
      setChat(current => [...new Map([...current, ...messages].map(item => [item.id, item])).values()]
        .sort((a, b) => a.id - b.id).slice(-50))
    }

    function refreshRanks() {
      if (rankTimer) return
      rankTimer = setTimeout(() => {
        request('/matches/demo/leaderboard').then(data => { if (active) setRanks(data) })
          .catch(() => { if (active) setError('Could not refresh the leaderboard.') })
          .finally(() => { rankTimer = null })
      }, 100)
    }

    function refreshExtras() {
      refreshRanks()
      request('/matches/demo/chat').then(mergeChat).catch(() => {
        if (active) setError('Could not load recent chat.')
      })
      request('/matches/demo/commentary').then(lines => {
        if (active) setCommentary(current => ({
          ...current, ...Object.fromEntries(lines.map(line => [line.seq, line])),
        }))
      }).catch(() => { if (active) setError('Could not load recent commentary.') })
      request('/matches/demo/summaries').then(([latest]) => {
        if (active && latest) setSummary(current => !current || latest.innings > current.innings ? latest : current)
      }).catch(() => { if (active) setError('Could not load the innings summary.') })
    }

    function retry() {
      clearTimeout(watchdog)
      if (!active) return
      setConnection('Reconnecting')
      const delay = Math.min(12000, 600 * 2 ** Math.min(attempt++, 5))
      timer = setTimeout(connect, delay)
    }

    function watchConnection() {
      clearTimeout(watchdog)
      // The demo normally produces a ball every 2.5 seconds. Recover a silently broken socket.
      watchdog = setTimeout(() => socket?.close(), 12000)
    }

    async function connect() {
      if (!active) return
      try {
        if (cursor === undefined) {
          const matches = await request('/matches')
          if (!active) return
          const demo = matches.find(item => item.id === 'demo')
          if (!demo) throw new Error('The demo match is unavailable.')
          setMatch(demo)
          const latest = demo.score?.seq ?? 0
          let saved = NaN
          try { saved = Number.parseInt(localStorage.getItem(cursorKey), 10) } catch { /* Storage is optional. */ }
          // A first visit shows recent deliveries. A reload resumes after the last processed ball.
          cursor = Number.isSafeInteger(saved) && saved >= 0 && saved <= latest ? saved : Math.max(0, latest - 30)
          // Restore the visible history after a reload without advancing the socket cursor.
          if (cursor > 0 && cursor > latest - 30) {
            const history = await request('/matches/demo/balls?since=' + Math.max(0, latest - 30))
              .catch(() => null)
            if (!active) return
            if (history) setFeed(history.balls.filter(ball => ball.seq <= cursor).slice(-30))
            else cursor = Math.max(0, latest - 30)
          }
          if (saved > latest) {
            try { localStorage.removeItem(cursorKey) } catch { /* Storage is optional. */ }
          }
          if (demo.score) {
            if (cachedScore && cachedScore.seq > demo.score.seq) {
              cachedScore = null
              setScore(null)
            }
            saveScore(demo.score)
          } else {
            cachedScore = null
            setScore(null)
          }
        }
        const url = new URL('/ws', location.href)
        url.protocol = location.protocol === 'https:' ? 'wss:' : 'ws:'
        url.search = new URLSearchParams({ matchId: 'demo', since: cursor })
        socket = new WebSocket(url)
        watchConnection()
        socket.onopen = () => {
          if (!active) return
          attempt = 0
          setConnection('Live')
          setError('')
          refreshExtras()
        }
        socket.onmessage = event => {
          if (!active) return
          const message = JSON.parse(event.data)
          if (message.type === 'ball' && message.seq > cursor) {
            watchConnection()
            if (message.seq !== cursor + 1) {
              socket.close()
              return
            }
            cursor = message.seq
            try { localStorage.setItem(cursorKey, String(cursor)) } catch { /* Storage is optional. */ }
            saveScore(message)
            setFeed(current => appendDelivery(current, message))
            if (message.overComplete || message.inningsComplete) refreshRanks()
          } else if (message.type === 'chat') {
            mergeChat([message])
          } else if (message.type === 'commentary') {
            setCommentary(current => {
              const recent = Object.fromEntries(Object.entries(current)
                .filter(([seq]) => Number(seq) >= cursor - 100))
              return { ...recent, [message.seq]: message }
            })
          } else if (message.type === 'innings_summary') {
            setSummary(current => !current || message.innings > current.innings ? message : current)
          }
        }
        socket.onclose = retry
        socket.onerror = () => socket.close()
      } catch (failure) {
        if (active) {
          setError(failure.message)
          retry()
        }
      }
    }

    connect()
    return () => {
      active = false
      clearTimeout(timer)
      clearTimeout(rankTimer)
      clearTimeout(watchdog)
      if (socket) {
        socket.onclose = null
        socket.onerror = null
        socket.close()
      }
    }
  }, [])

  return { match, score, feed, commentary, summary, chat, ranks, connection, error }
}
