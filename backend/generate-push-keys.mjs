import { generateKeyPairSync } from 'node:crypto'
import { writeFileSync } from 'node:fs'

const { privateKey } = generateKeyPairSync('ec', { namedCurve: 'prime256v1' })
const { x, y, d } = privateKey.export({ format: 'jwk' })
const raw = Buffer.concat([Buffer.from([4]), Buffer.from(x, 'base64url'), Buffer.from(y, 'base64url')])
const settings = 'VAPID_PUBLIC_KEY=' + raw.toString('base64url') + '\nVAPID_PRIVATE_KEY=' + d + '\n'
writeFileSync(new URL('./.push.properties', import.meta.url), settings, { mode: 0o600, flag: 'wx' })
console.log('Saved local Web Push keys to backend/.push.properties. Restart the backend to load them.')
