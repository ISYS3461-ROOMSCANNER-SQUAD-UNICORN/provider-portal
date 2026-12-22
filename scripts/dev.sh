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
# Compose parses .env quoting/interpolation. Never source .env as shell commands.
mock_enabled=$(docker compose config --environment | sed -n 's/^CP_MOCK_ENABLED=//p')
case "${mock_enabled:-false}" in
    true)
        docker compose --profile fake-cp up --build --detach --wait --wait-timeout 240
        ;;
    false)
        docker compose --profile fake-cp stop cp-mock
        docker compose up --build --detach --wait --wait-timeout 240
        ;;
    *)
        printf '%s\n' "CP_MOCK_ENABLED must be true or false." >&2
        exit 1
        ;;
esac
printf '%s\n' "Stack is healthy. Run docker compose ps to see the configured ports."
