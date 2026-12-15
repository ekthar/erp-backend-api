import createClient, { type Middleware } from "openapi-fetch";
import type { paths } from "./schema.gen";

/**
 * Typed client for the N-ONE ERP Engine API.
 *
 * `paths` is generated from the backend's committed `openapi.json`
 * (see scripts/export-openapi.sh in the backend repo), so every endpoint,
 * query/body/param shape and response type is compile-time checked against the
 * real Java controllers. If a DTO or endpoint changes on the backend, the
 * regenerated schema makes the mismatch a TypeScript error here.
 */
export type ErpPaths = paths;

export interface ErpClientOptions {
  /** API base URL, e.g. https://api.none-erp.example.com */
  baseUrl: string;
  /**
   * JWT access token provider. Pass a string, or a function that resolves the
   * current token (useful with refresh-token flows / auth stores).
   */
  token: string | (() => string | undefined | Promise<string | undefined>);
  /** Optional fetch overrides (custom headers, signal, etc.). */
  fetchOptions?: RequestInit;
}

/** Result envelope mirroring openapi-fetch: `data` on 2xx, `error` otherwise. */
export type ErpResult<TData, TError> =
  | { data: TData; error?: undefined }
  | { data?: undefined; error: TError };

export function createErpApiClient(options: ErpClientOptions) {
  const client = createClient<paths>({ baseUrl: options.baseUrl });

  const authMiddleware: Middleware = {
    async onRequest({ request }) {
      const token =
        typeof options.token === "function" ? await options.token() : options.token;
      if (token) {
        request.headers.set("Authorization", `Bearer ${token}`);
      }
      return request;
    },
  };
  client.use(authMiddleware);

  return client;
}

/**
 * Raw-response escape hatch for endpoints that return binary content
 * (Excel exports, barcode PNG previews, file imports). The generated schema
 * types these as Blob/unknown, but you often want the raw Response to stream
 * or inspect headers, so this helper bypasses JSON parsing entirely.
 */
export async function rawRequest(
  baseUrl: string,
  token: string | (() => string | undefined | Promise<string | undefined>),
  path: string,
  init?: RequestInit,
): Promise<Response> {
  const resolved =
    typeof token === "function" ? await token() : token;
  return fetch(`${baseUrl}${path}`, {
    ...init,
    headers: {
      ...(init?.headers ?? {}),
      ...(resolved ? { Authorization: `Bearer ${resolved}` } : {}),
    },
  });
}
