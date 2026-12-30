// Times the same search 200 times through nginx. Load bench-seed.sql first.
// Before: start the app with SEARCH_CACHE_TTL=0s. After: start it with SEARCH_CACHE_TTL=60s.
import { newPass } from './pass.mjs';

const url = `${process.env.PP_URL ?? 'http://127.0.0.1:8081'}/partner/v1/providers/search`;
const body = JSON.stringify({ city: 'Benchville', country: 'US', keyword: 'wifi', services: ['FREE_WIFI'] });

async function timeOneSearch() {
  const headers = { 'Content-Type': 'application/json', Authorization: `Bearer ${newPass()}` };
  const start = performance.now();
  const response = await fetch(url, { method: 'POST', headers, body });
  const { providers } = await response.json();
  const time = performance.now() - start;
  if (response.status !== 200 || providers.length !== 20) throw new Error(`Unexpected answer: ${response.status}`);
  return time;
}

for (let i = 0; i < 50; i++) await timeOneSearch(); // let Java warm up
const times = [];
for (let i = 0; i < 200; i++) times.push(await timeOneSearch());
times.sort((a, b) => a - b);
console.log(`median ${times[100].toFixed(1)} ms, 95% under ${times[189].toFixed(1)} ms, slowest ${times[199].toFixed(1)} ms`);
