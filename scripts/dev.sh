#!/bin/sh
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
if [ ! -f .env ]; then
    cp .env.example .env
    printf '%s\n' "Created .env with local-only credentials from .env.example."
fi
docker info >/dev/null 2>&1 || {
    printf '%s\n' "Start Docker Desktop, then run this command again." >&2
    exit 1
}
docker compose up --build --detach --wait --wait-timeout 240
printf '%s\n' "Stack is healthy. Run docker compose ps to see the configured ports."
