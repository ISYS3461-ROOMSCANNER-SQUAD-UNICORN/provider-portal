# Provider Portal frontend

React/Vite with JavaScript/JSX. Use Node 24.21.0 from the root .nvmrc.

```sh
# Run nvm use at the repository root first.
npm ci
npm run dev
npm run lint
npm test
npm run build
```

Vite serves http://127.0.0.1:5173 and proxies API/health requests to the backend.
The root .env supplies VITE_API_BASE_URL and API_PROXY_TARGET. Only VITE_ values may
reach the browser; never place credentials in them.

app owns the router and layout; features holds each slice's pages, hooks and API
services; shared holds reusable components and the HTTP client. Existing HTML mocks
are under src/shared/mocks. The overview is the working connection example; the other
routes are feature workspaces awaiting their owners' implementation.

See [the development guide](../docs/development.md) for the full stack and conventions.
