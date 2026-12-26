// Makes a development key pair so we can play CP on our own machine. Never use these keys outside local.
import { existsSync, readFileSync, writeFileSync } from 'node:fs';
import { createPublicKey, generateKeyPairSync } from 'node:crypto';

const file = new URL('../../.env.cp-dev-key', import.meta.url); // .env.* is ignored by git
if (!existsSync(file)) {
  const { privateKey } = generateKeyPairSync('rsa', { modulusLength: 2048 });
  writeFileSync(file, privateKey.export({ type: 'pkcs8', format: 'pem' }));
}
const publicKey = createPublicKey(readFileSync(file)).export({ type: 'spki', format: 'der' });
console.log(`CP_PUBLIC_KEY=${publicKey.toString('base64')}`);
