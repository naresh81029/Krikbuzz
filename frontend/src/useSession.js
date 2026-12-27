import { useEffect, useState } from 'react'

const sessionKey = 'krikbuzz-session'

// The browser uses exp for the sign-out timer. Spring validates the signature and role.
function expiresAt(token) {
  const payload = token.split('.')[1].replace(/-/g, '+').replace(/_/g, '/')
  return JSON.parse(atob(payload)).exp * 1000
}

function restore() {
  try {
    const saved = JSON.parse(sessionStorage.getItem(sessionKey))
    if (saved?.user?.email && expiresAt(saved.token) > Date.now()) return saved
  } catch {
    // Private browsing may restrict storage. Sign-in still works in memory.
  }
  return null
}

export function useSession() {
  const [session, setSession] = useState(restore)

  function changeSession(next) {
    try {
      if (next) sessionStorage.setItem(sessionKey, JSON.stringify(next))
      else sessionStorage.removeItem(sessionKey)
    } catch { /* The tab can still use its in-memory session. */ }
    setSession(next)
  }

  useEffect(() => {
    if (!session) return
    const logout = () => changeSession(null)
    const rejected = event => {
      if (event.detail === session.token) logout()
    }
    const timer = setTimeout(logout, Math.max(0, expiresAt(session.token) - Date.now()))
    window.addEventListener('krikbuzz-unauthorized', rejected)
    return () => {
      clearTimeout(timer)
      window.removeEventListener('krikbuzz-unauthorized', rejected)
    }
  }, [session])

  return [session, changeSession]
}
