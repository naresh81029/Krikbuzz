import { test } from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'

test('push distinguishes test receipts, ordinary balls and wickets', async () => {
  const events = {}
  const banners = []
  const receipts = []
  const self = {
    location: { href: 'http://localhost/sw.js?dev' },
    addEventListener: (name, listener) => { events[name] = listener },
    registration: { showNotification: async (title, options) => banners.push({ title, options }) },
    clients: { matchAll: async () => [{ postMessage: data => receipts.push(data.type) }] },
  }
  runInNewContext(readFileSync(new URL('../public/sw.js', import.meta.url), 'utf8'), { self, URL })
  function deliver(ball) {
    let pending
    events.push({ data: { json: () => ball }, waitUntil: task => { pending = task } })
    return pending
  }
  await deliver({ wicket: false })
  assert.equal(banners.length, 0)
  await deliver({ type: 'wicket-test' })
  assert.deepEqual(receipts, ['wicket-test-received'])
  await deliver({ wicket: true, seq: 42, battingTeam: 'Mumbai', batter: 'Raj', runs: 35, wickets: 2, overs: '2.4' })
  assert.equal(banners.length, 2)
  assert.equal(banners[1].options.tag, 'wicket-42')
  assert.match(banners[1].options.body, /Raj is out. 35\/2/)
})
