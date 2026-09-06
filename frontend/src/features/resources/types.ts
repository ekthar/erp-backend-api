import type { ReactNode } from "react";
import type { Page } from "@/lib/result";

/**
 * Configuration driving the generic ResourceScreen. Each module supplies thin async
 * callbacks (typed against the generated SDK at the config site) plus declarative
 * columns/fields; the framework renders list, detail sheet, and create/edit forms.
 */

export type Row = Record<string, unknown>;

export type RowValue = string | number | boolean | null | undefined;

export interface Column {
  key: string;
  label: string;
  align?: "left" | "right";
  /** Render override; defaults to the raw value with sensible formatting. */
  render?: (row: Row) => ReactNode;
}

export type FieldKind = "text" | "number" | "textarea" | "select" | "switch" | "date";

export interface FieldConfig {
  key: string;
  label: string;
  kind: FieldKind;
  required?: boolean;
  options?: { value: string; label: string }[];
  placeholder?: string;
  hint?: string;
  /** Fields only shown when editing (e.g. expectedVersion). */
  editOnly?: boolean;
}

export interface ListQuery {
  search?: string;
  page: number;
  size: number;
  /** Module-specific filter params (declared via ResourceConfig.filters). */
  [key: string]: unknown;
}

export interface ResourceConfig {
  /** Sidebar/route identity */
  id: string;
  title: string;
  singular: string;
  /** Permission gate for the whole screen (from /auth/me). */
  permission?: string;

  list: (query: ListQuery) => Promise<Page<Row>>;
  columns: Column[];

  /** Detail sheet: returns labeled fields, or omit for no detail view. */
  detail?: (row: Row) => Promise<[string, ReactNode][]>;
  /** Detail row key used to fetch; defaults to `id`. */
  detailKey?: string;

  /** Create/edit support; fields drive the modal form. */
  create?: (values: Record<string, unknown>) => Promise<void>;
  update?: (row: Row, values: Record<string, unknown>) => Promise<void>;
  fields?: FieldConfig[];

  /** Optional static filters rendered as selects in the toolbar. */
  filters?: {
    key: string;
    label: string;
    options: { value: string; label: string }[];
  }[];

  searchable?: boolean;
}

export function valueOf(row: Row, key: string): RowValue {
  const value = row[key];
  return value === undefined || value === null || typeof value === "object"
    ? (value === null ? null : "")
    : (value as RowValue);
}
