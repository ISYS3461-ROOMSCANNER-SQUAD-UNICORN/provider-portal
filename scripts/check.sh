#!/bin/sh
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
node -e 'if (Number(process.versions.node.split(".")[0]) !== 24) { console.error("Select Node 24 first: nvm use"); process.exit(1) }'
docker info >/dev/null 2>&1 || {
    printf '%s\n' "Start Docker Desktop: backend integration tests use temporary PostgreSQL/Redis containers." >&2
    exit 1
}
node --test tools/fake-cp/*.test.mjs
(
    cd frontend
    npm ci
    npm run lint
    npm test
    npm run build
)
(
    cd backend
    ./mvnw -B -ntp clean verify
)
