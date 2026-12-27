// Calls SEARCH-01 the way CP does: a signed one-minute pass, through nginx.
// Edit request.json to try other searches. Add --no-pass to see the 401.
// Add a path to read rooms instead: branches/<branchId>/rooms?limit=1 (SEARCH-02) or rooms/<roomId> (SEARCH-03).
import { readFileSync } from 'node:fs';
import { sign } from 'node:crypto';

const url = process.env.PP_URL ?? 'http://127.0.0.1:8081';
const encode = (value) => Buffer.from(JSON.stringify(value)).toString('base64url');

function newPass() {
  const privateKey = readFileSync(new URL('../../.env.cp-dev-key', import.meta.url));
  const expires = Math.floor(Date.now() / 1000) + 60;
  const content = `${encode({ alg: 'RS256', typ: 'JWT' })}.${encode({
    iss: 'CP_SERVICE', aud: 'PP_SERVICE', scope: 'CP_SERVICE', exp: expires,
  })}`;
  return `${content}.${sign('RSA-SHA256', Buffer.from(content), privateKey).toString('base64url')}`;
}

const headers = { 'Content-Type': 'application/json' };
if (!process.argv.includes('--no-pass')) headers.Authorization = `Bearer ${newPass()}`;
const path = process.argv.slice(2).find((argument) => !argument.startsWith('--'));
const response = path
  ? await fetch(`${url}/partner/v1/${path}`, { headers })
  : await fetch(`${url}/partner/v1/providers/search`, {
    method: 'POST', headers, body: readFileSync(new URL('request.json', import.meta.url)),
  });
console.log(response.status);
const text = await response.text();
try { console.log(JSON.stringify(JSON.parse(text), null, 2)); } catch { console.log(text); }
