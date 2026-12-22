import { readFile } from 'node:fs/promises'
import { join } from 'node:path'
import { serviceToken } from './auth.mjs'

if (process.env.CP_MOCK_ENABLED !== 'true') throw new Error('Token helper is for the enabled fake CP only')
const privateKey = await readFile(join(process.env.CP_MOCK_STATE_DIR || '/app/state', 'mock-pp-private.pem'), 'utf8')
console.log(serviceToken(privateKey))
