# @ruledbook/erp-api-client

Typed TypeScript SDK for the RULEDBOOK ERP Engine API. **Generated from the
backend's OpenAPI contract — do not edit `src/schema.gen.ts` by hand.**

## How it works

```
backend (Spring Boot) ──▶ openapi.json ──▶ openapi-typescript ──▶ src/schema.gen.ts
     (source of truth)      (committed        (npm run generate,      (13k+ lines of
                             at repo root)     deterministic)          exact TS types)
```

When the backend API changes: run `./scripts/export-openapi.sh` in the backend
repo, copy the new `openapi.json` here (or consume the backend repo directly),
run `npm run generate`, and TypeScript will flag every frontend call that no
longer matches.

## Install (frontend repo)

```bash
# Option A: from a git URL
npm install git+ssh://git@your-git-host/erp-backend-api.git#path=sdk

# Option B: publish to a private registry, then
npm install @ruledbook/erp-api-client
```

## Usage (React)

```tsx
import { createErpApiClient } from "@ruledbook/erp-api-client";

// once, at app startup
export const api = createErpApiClient({
  baseUrl: import.meta.env.VITE_API_URL,
  token: () => localStorage.getItem("accessToken") ?? undefined,
});

// anywhere — fully typed, with autocomplete
const { data, error } = await api.GET("/api/v1/sales/{id}", {
  params: { path: { id: saleId } },
});
if (error) { /* typed error shape */ }
// data is the exact SaleResponse the Java backend returns

const { data: created } = await api.POST("/api/v1/customers", {
  body: { name: "Acme", /*...*/ },   // body is compile-time checked
});
```

## Binary endpoints (Excel export, barcode PNG, file import)

JSON endpoints use `api.GET/POST/...`. For endpoints returning files, use the
raw escape hatch:

```ts
import { rawRequest } from "@ruledbook/erp-api-client";

const res = await rawRequest(baseUrl, token, "/api/v1/purchasing/export.xlsx");
const blob = await res.blob(); // then trigger a download
```

## Regenerating

```bash
# from the backend repo root
./scripts/export-openapi.sh

# then in this folder
npm run generate && npm run typecheck
```
