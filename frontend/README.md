# Ruledbook ERP Console

The web console for the RULEDBOOK ERP backend, in a monochrome Apple design
language: a single grayscale ramp, system font stack, hairline borders,
frosted-glass chrome, light/dark themes (auto via the OS plus a manual toggle).

## Stack

- React 18 + Vite + TypeScript, Tailwind CSS v4
- `@ruledbook/erp-api-client` — the committed TypeScript SDK (`../sdk`), consumed
  directly from source through a Vite alias so every call is typed against the
  backend's current OpenAPI contract; regenerate the contract with
  `scripts/export-openapi.sh` + `cd sdk && npm run generate` and the console
  type-checks against it
- TanStack Query for data, React Router for navigation, react-hook-form + zod
  for forms

## Run

```bash
cd frontend
npm install
npm run dev        # http://localhost:3000, proxies /api -> localhost:8080
```

Start the backend on 8080 (`./mvnw spring-boot:run` with your usual env). In
development the Vite proxy forwards `/api`, so no backend CORS configuration is
needed; in production set `VITE_API_URL` to the API origin (or serve both from
one origin) and log in with any backend account.

## Architecture

- `src/lib/` — API client, auth (login + 2FA + silent refresh), theme, formatters
- `src/components/ui.tsx` — the design-system primitives (buttons, fields,
  table scaffolding, sheets, modals, toasts, badges, stat tiles)
- `src/features/resources/` — the generic `ResourceScreen` factory plus one thin
  config per standard module (columns, form fields, typed endpoint calls); most
  module screens are configs, not bespoke code
- `src/features/<module>/` — bespoke screens where the workflow demands it:
  dashboard, customers, products, sales, purchasing lifecycle, licensing,
  product/weighing imports

## Conventions

- No accent colors: status is expressed through grayscale emphasis levels and
  labels, never hue
- Money renders INR-first with `en-IN` grouping (`src/lib/format.ts`)
- Sidebar entries are permission-aware from `GET /api/v1/auth/me`; a screen
  without its `module:action` permission renders an explanatory "No access"
  state instead of failing

## Out of scope (v1)

Realtime/websocket features, print layouts (invoices/labels), i18n beyond
en-IN defaults, and native mobile layouts (the console is responsive down to
tablet width).
