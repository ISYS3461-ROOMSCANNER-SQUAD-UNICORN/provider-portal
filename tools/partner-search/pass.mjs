// CP's signed one-minute pass, made with the development key from keys.mjs.
import { readFileSync } from 'node:fs';
import { sign } from 'node:crypto';

const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');

export function newPass() {
  const privateKey = readFileSync(new URL('../../.env.cp-dev-key', import.meta.url));
  const expires = Math.floor(Date.now() / 1000) + 60;
  const content = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode({
    iss: 'CP_SERVICE', aud: 'PP_SERVICE', scope: 'CP_SERVICE', exp: expires,
  })}`;
  return `${content}.${sign('RSA-SHA256', Buffer.from(content), privateKey).toString('base64url')}`;
}
