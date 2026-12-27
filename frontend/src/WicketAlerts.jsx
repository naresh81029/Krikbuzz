import React, { useEffect, useRef, useState } from 'react'
import { request } from './client.js'

const path = '/matches/demo/push'
const localKey = 'krikbuzz-tab-wicket-alerts'

function serverKey(value) {
  const encoded = value.replace(/-/g, '+').replace(/_/g, '/')
  return Uint8Array.from(atob(encoded), char => char.charCodeAt(0))
}

function permissionHelp() {
  return 'Notifications are blocked for ' + location.host +
    '. Open the site settings next to the address bar, set Notifications to Allow, then reload.'
}

function tabAlertsEnabled() {
  try { return sessionStorage.getItem(localKey) === 'on' } catch { return false }
}

export default function WicketAlerts({ token, score, connection }) {
  const [registration, setRegistration] = useState(null)
  const [subscription, setSubscription] = useState(null)
  const [key, setKey] = useState('')
  const [message, setMessage] = useState('')
  const [busy, setBusy] = useState(false)
  const [tabOnly, setTabOnly] = useState(false)
  const lastSeq = useRef(score?.seq)
  const [lastWicket, setLastWicket] = useState('')
  const received = useRef(false)
  const timer = useRef()

  useEffect(() => {
    function confirm(event) {
      if (event.data?.type !== 'wicket-test-received') return
      received.current = true
      clearTimeout(timer.current)
      setMessage('Push reached this browser. If no banner appeared, check Windows notifications and Do not disturb.')
    }
    navigator.serviceWorker?.addEventListener('message', confirm)
    return () => {
      clearTimeout(timer.current)
      navigator.serviceWorker?.removeEventListener('message', confirm)
    }
  }, [])

  async function testAlert(remote) {
    clearTimeout(timer.current)
    setBusy(true)
    try {
      if (!remote) {
        await registration.showNotification('Krikbuzz Live · Browser test', {
          body: 'This is a local test of wicket alerts.', icon: '/icon-192.png',
        })
        setMessage('Browser test sent. Check Windows notifications with Win + N.')
        return
      }
      received.current = false
      setMessage('Sending a test through the server…')
      await request(path + '/test', { method: 'POST', token, body: subscription.toJSON() })
      if (!received.current) {
        setMessage('Push provider accepted the test. Waiting for this browser…')
        timer.current = setTimeout(() => setMessage(
          'No push confirmation after 15 seconds. Close all Krikbuzz tabs, reopen and try again.'
        ), 15000)
      }
    } catch (error) {
      setMessage(Notification.permission === 'denied' ? permissionHelp() :
        remote ? 'Push test failed. Restart the updated backend, check the STS console and retry after 15 seconds.' : error.message)
    } finally {
      setBusy(false)
    }
  }

  function setTabAlerts(enabled) {
    setTabOnly(enabled)
    try {
      if (enabled) sessionStorage.setItem(localKey, 'on')
      else sessionStorage.removeItem(localKey)
    } catch { /* Tab storage is optional. */ }
  }

  useEffect(() => {
    if (!window.isSecureContext || !('Notification' in window && 'serviceWorker' in navigator)) {
      setMessage('Wicket alerts need HTTPS or localhost and a browser with notification support.')
      return
    }
    let active = true
    async function load() {
      const worker = await navigator.serviceWorker.ready
      const config = await request(path).catch(() => null)
      const current = worker.pushManager
        ? await worker.pushManager.getSubscription().catch(() => null) : null
      if (!active) return
      setRegistration(worker)
      setKey(config?.publicKey || '')
      if (Notification.permission !== 'granted') return
      if (current && config?.publicKey) {
        const previous = current.options.applicationServerKey
        const expected = serverKey(config.publicKey)
        if (previous && (previous.byteLength !== expected.length ||
            !new Uint8Array(previous).every((byte, index) => byte === expected[index]))) {
          await current.unsubscribe()
          if (active) setMessage('The alert key changed. Enable wicket alerts again.')
          return
        }
        // A database reset can leave a valid browser subscription without a server record.
        await request(path, { method: 'POST', token, body: current.toJSON() })
        if (active) {
          setSubscription(current)
          setTabAlerts(false)
        }
      } else if (tabAlertsEnabled()) {
        setTabOnly(true)
      }
    }
    load().catch(() => { if (active) setMessage('Could not restore alerts. Try enabling them again.') })
    return () => { active = false }
  }, [token])

  useEffect(() => {
    const previous = lastSeq.current
    lastSeq.current = score?.seq
    if (!(tabOnly || subscription) || !registration || connection !== 'Live' || !score?.wicket ||
        previous == null || score.seq !== previous + 1) return
    setLastWicket(`Wicket! ${score.batter} out · ${score.runs}/${score.wickets} at ${score.overs} overs · Innings ${score.innings}`)
    // Use the same tag as Web Push so a delayed push replaces the local banner.
    const tag = 'wicket-' + score.seq
    registration.getNotifications({ tag }).then(existing => {
      if (existing.length) return
      return registration.showNotification('Wicket! ' + score.battingTeam, {
      body: `${score.batter} is out. ${score.runs}/${score.wickets} after ${score.overs} overs.`,
        tag, icon: '/icon-192.png',
      })
    }).catch(() => {
      setTabAlerts(false)
      setMessage(Notification.permission === 'denied' ? permissionHelp() : 'Your browser could not display the alert.')
    })
  }, [score, connection, registration, tabOnly, subscription])

  async function toggle() {
    clearTimeout(timer.current)
    setLastWicket('')
    setBusy(true)
    setMessage('')
    try {
      if (tabOnly) {
        setTabAlerts(false)
        return
      }
      if (subscription) {
        await request(path, { method: 'DELETE', token, body: subscription.toJSON() })
        await subscription.unsubscribe()
        setSubscription(null)
        return
      }
      let permission = Notification.permission
      if (permission === 'default') permission = await Notification.requestPermission()
      if (permission !== 'granted') {
        setMessage(permission === 'denied' ? permissionHelp() : 'Choose Allow when the browser asks for notifications.')
        return
      }

      // Some browsers allow local notifications but cannot register with a background push provider.
      let created
      if (key && registration.pushManager) {
        try {
          created = await registration.pushManager.subscribe({
            userVisibleOnly: true, applicationServerKey: serverKey(key),
          })
        } catch {
          if (Notification.permission === 'denied') {
            setMessage(permissionHelp())
            return
          }
        }
      }
      if (!created) {
        setTabAlerts(true)
        return
      }
      try {
        await request(path, { method: 'POST', token, body: created.toJSON() })
        setSubscription(created)
      } catch (error) {
        await created.unsubscribe().catch(() => {})
        throw error
      }
    } catch (error) {
      setMessage(Notification.permission === 'denied' ? permissionHelp() : error.message)
    } finally {
      setBusy(false)
    }
  }

  if (!registration && !message) return null
  const enabled = Boolean(subscription || tabOnly)
  return <div className="mt-3">
    {registration && <button type="button" className="btn btn-sm btn-outline-light" disabled={busy}
      aria-pressed={enabled} onClick={toggle}>
      {busy ? 'Updating…' : enabled ? 'Disable wicket alerts' : 'Enable wicket alerts'}
    </button>}
    {enabled && <button type="button" className="btn btn-sm btn-outline-light ms-2"
      disabled={busy} onClick={() => testAlert(false)}>Test browser alert</button>}
    {subscription && <button type="button" className="btn btn-sm btn-outline-light ms-2"
      disabled={busy} onClick={() => testAlert(true)}>Test background push</button>}
    {enabled && lastWicket && <div role="status" className="alert alert-warning mt-2 mb-0">{lastWicket}</div>}
    <p role="status" className="mt-2 mb-0">{message || (tabOnly
      ? 'Background push is unavailable. Wicket alerts are on while this tab is open and signed in.'
      : subscription ? 'Subscribed to wicket alerts. Test background push to check delivery.' : '')}</p>
  </div>
}
