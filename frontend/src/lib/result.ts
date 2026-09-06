/** Shared page envelope matching the backend PageResponse. */
export interface Page<T> {
  content?: T[];
  page?: number;
  size?: number;
  totalElements?: number;
  totalPages?: number;
  first?: boolean;
  last?: boolean;
}

/** Normalizes the SDK's { data, error } result into a promise of data. */
export async function paged<T>(result: {
  data?: Page<T>;
  error?: unknown;
}): Promise<Page<T>> {
  if (result.error) {
    const err = result.error as { message?: string };
    throw new Error(err.message ?? "Request failed");
  }
  return (
    result.data ?? { content: [], page: 0, size: 0, totalElements: 0, totalPages: 0 }
  );
}

export async function one<T>(result: { data?: T; error?: unknown }): Promise<T> {
  if (result.error) {
    const err = result.error as { message?: string };
    throw new Error(err.message ?? "Request failed");
  }
  return result.data as T;
}
