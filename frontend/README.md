# TalentOS web app

Angular 22 (standalone components, signals, zoneless) with Angular Material. Needs Node 26 (or ^24.15).

```bash
npm install
npm start          # http://localhost:4200, API calls proxied to http://localhost:8080 (start the backend first)
npm test           # unit tests (Vitest), add -- --watch=false for a single run
npm run build      # production build in dist/
```

## How it talks to the API

- **Typed client**: `src/app/api/` is generated from `../docs/api/openapi.json` by `npm run api`
  (runs automatically before start/build/test, and is gitignored). After changing a controller,
  re-export the spec (`node docs/api/export-openapi.mjs`) and the compiler shows what broke.
- **Same origin**: `proxy.conf.json` forwards `/api` to the backend, so the browser sees one site.
  That is what lets it send the refresh cookie (SameSite=Strict) without any CORS credentials.
- **Tokens**: the access token (15 min) is kept only in memory (`AuthStore`). The refresh token is the
  HttpOnly `talentos_refresh` cookie: JavaScript never sees it. On start-up the app calls
  `/auth/refresh` to restore the session; on a 401 the interceptor refreshes once and retries once.
- **Permissions**: menu entries and route guards use the permissions from `/auth/me`. That only
  shapes the UI; the API checks every call itself.
- **Email links**: the backend's emails point at `/verify-email?token=…` and `/reset-password?token=…`
  on this app (`APP_PUBLIC_URL`, default http://localhost:4200).

Local email: run Mailpit (`docker run -d -p 1025:1025 -p 8025:8025 axllent/mailpit`) and open
http://localhost:8025 to click the links.
