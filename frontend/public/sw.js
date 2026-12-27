const CACHE = 'krikbuzz-shell-v1'
const development = new URL(self.location.href).searchParams.has('dev')

self.addEventListener('push', event => {
  const ball = event.data?.json()
  if (ball?.type === 'wicket-test') {
    event.waitUntil((async () => {
      await self.registration.showNotification('Krikbuzz Live · Push test', {
        body: 'Your browser received a test alert from the server.',
        icon: '/icon-192.png',
      })
      const tabs = await self.clients.matchAll({ type: 'window', includeUncontrolled: true })
      for (const tab of tabs) tab.postMessage({ type: 'wicket-test-received' })
    })())
    return
  }
  if (!ball?.wicket) return
  event.waitUntil(self.registration.showNotification('Wicket! ' + ball.battingTeam, {
    body: `${ball.batter} is out. ${ball.runs}/${ball.wickets} after ${ball.overs} overs.`,
    tag: 'wicket-' + ball.seq,
    icon: '/icon-192.png',
  }))
})

self.addEventListener('notificationclick', event => {
  event.notification.close()
  event.waitUntil((async () => {
    const windows = await self.clients.matchAll({ type: 'window' })
    return windows.length ? windows[0].focus() : self.clients.openWindow('/')
  })())
})
const SHELL_FILES = ['/manifest.webmanifest', '/icon-192.png', '/icon-512.png']

self.addEventListener('install', event => {
  if (development) return
  event.waitUntil((async () => {
    const cache = await caches.open(CACHE)
    const response = await fetch('/', { cache: 'reload' })
    if (!response.ok) throw new Error('App shell unavailable')
    const html = await response.clone().text()
    const assets = [...html.matchAll(/(?:src|href)="(\/assets\/[^"]+)"/g)].map(match => match[1])
    await cache.addAll([...assets, ...SHELL_FILES])
    await cache.put('/', response)
  })())
})

self.addEventListener('activate', event => {
  event.waitUntil(self.clients.claim())
})

self.addEventListener('fetch', event => {
  if (development) return
  const url = new URL(event.request.url)
  if (event.request.method !== 'GET' || url.origin !== self.location.origin) return
  if (event.request.mode === 'navigate' && url.pathname === '/') {
    event.respondWith((async () => {
      try {
        const response = await fetch(event.request)
        if (response.ok) await (await caches.open(CACHE)).put('/', response.clone())
        return response
      } catch {
        return await caches.match('/') || Response.error()
      }
    })())
  } else if (url.pathname.startsWith('/assets/') || SHELL_FILES.includes(url.pathname)) {
    event.respondWith((async () => {
      // Precache fetches and module requests can send different Origin headers.
      // These same-origin public files are identical for either request.
      const cache = await caches.open(CACHE)
      const cached = await cache.match(event.request, { ignoreVary: true })
      if (cached) return cached
      const response = await fetch(event.request)
      if (response.ok) await cache.put(event.request, response.clone())
      return response
    })())
  }
})
