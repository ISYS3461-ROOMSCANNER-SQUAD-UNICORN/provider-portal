#!/bin/sh
set -eu
frontend_base=${1:-http://127.0.0.1:8081}
backend_base=${2:-http://127.0.0.1:8080}
mail_base=${3:-http://127.0.0.1:8025}
storage_base=${4:-http://127.0.0.1:9090}
smoke_dir=$(mktemp -d "${TMPDIR:-/tmp}/roomscanner-smoke.XXXXXX")
trap 'rm -f "$smoke_dir/countries.json" "$smoke_dir/health.json" "$smoke_dir/page.html"; rmdir "$smoke_dir"' EXIT HUP INT TERM
curl --fail --silent --show-error "$frontend_base/api/v1/reference/countries" > "$smoke_dir/countries.json"
curl --fail --silent --show-error "$frontend_base/actuator/health" > "$smoke_dir/health.json"
curl --fail --silent --show-error "$frontend_base/bookings" > "$smoke_dir/page.html"
node --input-type=module - "$smoke_dir" <<'JS'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
const directory = process.argv[2]
const countries = JSON.parse(readFileSync(directory + '/countries.json', 'utf8'))
assert.deepEqual(countries.map(country => country.code).sort(), ['CA', 'US'])
assert.ok(countries.every(country => typeof country.name === 'string' && country.name.length > 0))
assert.equal(JSON.parse(readFileSync(directory + '/health.json', 'utf8')).status, 'UP')
assert.match(readFileSync(directory + '/page.html', 'utf8'), /RoomScanner Provider Portal/)
JS
code=$(curl --silent --show-error --output /dev/null --write-out '%{http_code}' "$backend_base/partner/v1/bookings")
[ "$code" = 401 ] || { printf 'Expected a closed partner API (401), got %s\n' "$code" >&2; exit 1; }
curl --fail --silent --show-error --output /dev/null "$mail_base/readyz"
curl --fail --silent --show-error --retry 5 --retry-connrefused --output /dev/null "$storage_base/roomscanner-images/"
printf '%s\n' "PASS: email catcher, photo storage bucket, frontend proxy, migrated country data, infrastructure health, deep-link fallback and partner API isolation."
