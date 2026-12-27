import test from 'node:test'
import assert from 'node:assert/strict'
import { appendDelivery, predictionTarget } from './client.js'

test('selects the next unstarted over and rolls over to the next innings', () => {
  assert.deepEqual(predictionTarget(null), { innings: 1, over: 1 })
  assert.deepEqual(predictionTarget({ innings: 1, over: 2 }), { innings: 1, over: 3 })
  assert.deepEqual(predictionTarget({ innings: 1, over: 5 }), { innings: 2, over: 1 })
  assert.deepEqual(predictionTarget({ innings: 2, over: 3, inningsComplete: true }), { innings: 3, over: 1 })
})

test('keeps delivery order, drops replays already present, and limits history', () => {
  const feed = [{ seq: 3 }, { seq: 4 }]
  assert.equal(appendDelivery(feed, { seq: 4 }), feed)
  assert.deepEqual(appendDelivery(feed, { seq: 5 }, 2), [{ seq: 4 }, { seq: 5 }])
})
