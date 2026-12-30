#!/bin/sh
set -eu
cd "$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)"
if [ ! -f .env ]; then
    cp .env.example .env
    printf '%s\n' "Created .env with local-only credentials from .env.example."
fi
if ! grep -q '^PP_PRIVATE_KEY=.' .env; then
    # One line each, without the PEM header and footer, because .env values cannot span lines.
    pp_key=$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 2>/dev/null)
    pp_public=$(printf '%s\n' "$pp_key" | openssl pkey -pubout)
    one_line() { printf '%s\n' "$1" | sed '/-----/d' | tr -d '\r\n'; }
    printf '\nPP_PRIVATE_KEY=%s\nPP_PUBLIC_KEY=%s\n' "$(one_line "$pp_key")" "$(one_line "$pp_public")" >> .env
    printf '%s\n' "Added a local-only key pair for signing calls to CP to .env."
fi
if ! grep -q '^PAYPAL_KEYS_SECRET=.' .env; then
    printf '\nPAYPAL_KEYS_SECRET=%s\n' "$(openssl rand -base64 32)" >> .env
    printf '%s\n' "Added a local-only secret for encrypting hotels' PayPal keys to .env."
fi
if ! grep -q '^AUTH_JWE_KEY=.\{32\}' .env; then
    printf '\nAUTH_JWE_KEY=%s\n' "$(openssl rand -base64 32)" >> .env
    printf '%s\n' "Added a local-only key for encrypting login tokens to .env."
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
