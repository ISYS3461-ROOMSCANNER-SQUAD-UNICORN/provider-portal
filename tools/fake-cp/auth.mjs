import { createPublicKey, generateKeyPairSync, sign, verify } from 'node:crypto'
import { mkdir, readFile, writeFile } from 'node:fs/promises'
import { join } from 'node:path'

// Development-only PP identity. Never used by PP's real partner authentication.
export async function developmentKeys(directory) {
  await mkdir(directory, { recursive: true, mode: 0o700 })
  const path = join(directory, 'mock-pp-private.pem')
  let privateKey
  try {
    privateKey = await readFile(path, 'utf8')
  } catch (error) {
    if (error.code !== 'ENOENT') throw error
    const pair = generateKeyPairSync('rsa', { modulusLength: 2048,
      privateKeyEncoding: { type: 'pkcs8', format: 'pem' },
      publicKeyEncoding: { type: 'spki', format: 'pem' } })
    privateKey = pair.privateKey
    await writeFile(path, privateKey, { mode: 0o600, flag: 'wx' })
  }
  return { privateKey, publicKey: createPublicKey(privateKey) }
}

// PP_PUBLIC_KEY from .env: PEM without its header and footer, on one line.
export function ppPublicKey(base64) {
  return createPublicKey({ key: Buffer.from(base64, 'base64'), format: 'der', type: 'spki' })
}

export function serviceToken(privateKey, overrides = {}) {
  const now = Math.floor(Date.now() / 1000)
  const claims = { iss: 'PP_SERVICE', aud: 'CP_SERVICE', scope: 'PP_SERVICE', iat: now, exp: now + 60, ...overrides }
  const header = Buffer.from(JSON.stringify({ alg: 'RS256', typ: 'JWT' })).toString('base64url')
  const body = Buffer.from(JSON.stringify(claims)).toString('base64url')
  const input = `${header}.${body}`
  return `${input}.${sign('RSA-SHA256', Buffer.from(input), privateKey).toString('base64url')}`
}

export function authenticate(authorization, publicKeys) {
  try {
    const match = /^Bearer ([A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+)$/.exec(authorization || '')
    if (!match) return 401
    const [header, body, signature] = match[1].split('.')
    const metadata = JSON.parse(Buffer.from(header, 'base64url'))
    if (metadata.alg !== 'RS256' || metadata.crit !== undefined) return 401
    const signed = Buffer.from(`${header}.${body}`)
    if (!publicKeys.some(key => verify('RSA-SHA256', signed, key, Buffer.from(signature, 'base64url')))) return 401
    const claims = JSON.parse(Buffer.from(body, 'base64url'))
    if (claims.iss !== 'PP_SERVICE' || claims.aud !== 'CP_SERVICE'
        || !Number.isInteger(claims.exp) || claims.exp <= Math.floor(Date.now() / 1000)) return 401
    if (typeof claims.scope !== 'string' || !claims.scope.split(' ').includes('PP_SERVICE')) return 403
    return 200
  } catch {
    return 401
  }
}
