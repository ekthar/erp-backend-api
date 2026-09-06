import { createErpApiClient } from "@ruledbook/erp-api-client";
import { tokenStore } from "./auth-tokens";

/**
 * Single API client for the console. The base URL defaults to the Vite dev proxy
 * ("/api" -> localhost:8080); set VITE_API_URL for a direct origin in production.
 */
export const api = createErpApiClient({
  baseUrl: import.meta.env.VITE_API_URL ?? "",
  // The SDK resolves the token per request, so silent refreshes are picked up
  // without recreating the client.
  token: () => tokenStore.access() ?? undefined,
});

export { rawRequest } from "@ruledbook/erp-api-client";

/** Normalizes the SDK's { data, error } envelope into data or a thrown ApiError. */
export class ApiError extends Error {
  readonly status: number;
  readonly validationErrors: Record<string, string> | null;

  constructor(status: number, message: string, validationErrors: Record<string, string> | null) {
    super(message);
    this.status = status;
    this.validationErrors = validationErrors;
  }
}

export function unwrap<T>(result: { data: T; error: unknown }): T {
  if (result.error) {
    const err = result.error as { message?: string; validationErrors?: Record<string, string> };
    throw new ApiError(
      (result as { response?: { status?: number } }).response?.status ?? 0,
      err.message ?? "Request failed",
      err.validationErrors ?? null,
    );
  }
  return result.data;
}
