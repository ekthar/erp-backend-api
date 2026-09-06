import { useCallback, useEffect, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import {
  Badge,
  Button,
  EmptyState,
  Field,
  IconButton,
  KeyValueList,
  Modal,
  SelectField,
  Skeleton,
  Switch,
  TextArea,
  TextField,
  Toast,
  useToast,
} from "@/components/ui";
import { Icon } from "@/components/icons";
import type { FieldConfig, ResourceConfig, Row } from "./types";
export type { ResourceConfig };



/**
 * Generic list screen for the standard CRUD modules: toolbar (search + filters +
 * create), table bound to the backend PageResponse, optional detail slide-over, and
 * create/edit modals driven by declarative field configs.
 */

const PAGE_SIZE = 20;

export function ResourceScreen({ config }: { config: ResourceConfig }) {
  const [search, setSearch] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<Record<string, string>>({});
  const [detailRow, setDetailRow] = useState<Row | null>(null);
  const [formState, setFormState] = useState<
    { mode: "create" } | { mode: "edit"; row: Row } | null
  >(null);
  const [toast, setToast, clearToast] = useToast();
  const queryClient = useQueryClient();

  useEffect(() => {
    const timer = setTimeout(() => {
      setDebouncedSearch(search);
      setPage(0);
    }, 250);
    return () => clearTimeout(timer);
  }, [search]);

  const listQuery = useQuery({
    queryKey: ["resource", config.id, debouncedSearch, page, filters],
    queryFn: () =>
      config.list({
        search: debouncedSearch || undefined,
        page,
        size: PAGE_SIZE,
        ...(config.filters ? filters : {}),
      }),
  });

  const invalidate = useCallback(
    () => queryClient.invalidateQueries({ queryKey: ["resource", config.id] }),
    [queryClient, config.id],
  );

  const closeForm = () => setFormState(null);

  const table = listQuery.data;

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-5 flex items-end justify-between gap-4">
        <div>
          <h1 className="text-[26px] font-bold leading-tight tracking-tight">{config.title}</h1>
          {table && (
            <p className="tabular mt-0.5 text-[12px] text-secondary">
              {table.totalElements ?? 0} {table.totalElements === 1 ? "record" : "records"}
            </p>
          )}
        </div>
        {config.create && (
          <Button variant="primary" icon="plus" onClick={() => setFormState({ mode: "create" })}>
            New {config.singular}
          </Button>
        )}
      </header>

      <div className="mb-3 flex flex-wrap items-center gap-2">
        {config.searchable !== false && (
          <div className="relative w-72">
            <Icon
              name="search"
              size={15}
              className="pointer-events-none absolute left-3 top-1/2 -translate-y-1/2 text-tertiary"
            />
            <TextField
              value={search}
              onChange={(event) => setSearch(event.target.value)}
              placeholder={`Search ${config.title.toLowerCase()}`}
              className="!pl-9"
            />
          </div>
        )}
        {config.filters?.map((filter) => (
          <SelectField
            key={filter.key}
            value={filters[filter.key] ?? ""}
            onChange={(event) => {
              setFilters((current) => ({
                ...current,
                [filter.key]: event.target.value,
              }));
              setPage(0);
            }}
            className="!w-auto"
          >
            <option value="">{filter.label}</option>
            {filter.options.map((option) => (
              <option key={option.value} value={option.value}>
                {option.label}
              </option>
            ))}
          </SelectField>
        ))}
      </div>

      <div className="overflow-hidden rounded-apple-lg border border-line bg-surface">
        {listQuery.isPending ? (
          <div className="space-y-3 p-4">
            {Array.from({ length: 8 }).map((_, index) => (
              <Skeleton key={index} className="h-9 w-full" />
            ))}
          </div>
        ) : listQuery.isError ? (
          <EmptyState icon="warning" title="Could not load records" hint={String(listQuery.error)} />
        ) : !table || (table.content?.length ?? 0) === 0 ? (
          <EmptyState
            title={`No ${config.title.toLowerCase()} found`}
            hint={debouncedSearch ? "Try a different search." : "Create the first record to get started."}
          />
        ) : (
          <>
            <div className="overflow-x-auto">
              <table className="w-full text-[13px]">
                <thead>
                  <tr className="border-b border-line text-left text-[11px] uppercase tracking-wide text-tertiary">
                    {config.columns.map((column) => (
                      <th
                        key={column.key}
                        className={`px-4 py-2.5 font-medium ${column.align === "right" ? "text-right" : ""}`}
                      >
                        {column.label}
                      </th>
                    ))}
                    {(config.detail || config.update) && <th className="w-10" />}
                  </tr>
                </thead>
                <tbody>
                  {(table.content ?? []).map((row, index) => (
                    <tr
                      key={String(row.id ?? index)}
                      className="border-b border-line/60 last:border-0 transition-colors duration-100 hover:bg-recessed"
                    >
                      {config.columns.map((column) => (
                        <td
                          key={column.key}
                          className={`px-4 py-2.5 ${column.align === "right" ? "tabular text-right" : ""}`}
                        >
                          {column.render ? column.render(row) : displayValue(row[column.key])}
                        </td>
                      ))}
                      {(config.detail || config.update) && (
                        <td className="px-2 py-2 text-right">
                          <IconButton
                            icon="chevronRight"
                            label="Open"
                            onClick={() => {
                              if (config.detail) {
                                setDetailRow(row);
                              } else {
                                setFormState({ mode: "edit", row });
                              }
                            }}
                          />
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="flex items-center justify-between border-t border-line px-4 py-2.5 text-[12px] text-secondary">
              <span className="tabular">
                Page {(table.page ?? 0) + 1} of {Math.max(table.totalPages ?? 1, 1)}
              </span>
              <div className="flex items-center gap-1">
                <IconButton
                  icon="chevronLeft"
                  label="Previous page"
                  disabled={table.first ?? page === 0}
                  onClick={() => setPage((current) => Math.max(current - 1, 0))}
                />
                <IconButton
                  icon="chevronRight"
                  label="Next page"
                  disabled={table.last ?? page >= (table.totalPages ?? 1) - 1}
                  onClick={() => setPage((current) => current + 1)}
                />
              </div>
            </div>
          </>
        )}
      </div>

      {detailRow && (
        <DetailSheet
          config={config}
          row={detailRow}
          onClose={() => setDetailRow(null)}
          onEdit={(row) => {
            setDetailRow(null);
            setFormState({ mode: "edit", row });
          }}
        />
      )}

      {formState && (
        <ResourceForm
          config={config}
          mode={formState.mode}
          row={formState.mode === "edit" ? formState.row : undefined}
          onClose={closeForm}
          onSaved={() => {
            closeForm();
            void invalidate();
            setToast(`${config.singular} ${formState.mode === "create" ? "created" : "updated"}`);
          }}
        />
      )}

      <Toast message={toast} onDone={clearToast} />
    </div>
  );
}

function displayValue(value: unknown): string {
  if (value === null || value === undefined || value === "") return "—";
  if (typeof value === "boolean") return value ? "Yes" : "No";
  return String(value);
}

function DetailSheet({
  config,
  row,
  onClose,
  onEdit,
}: {
  config: ResourceConfig;
  row: Row;
  onClose: () => void;
  onEdit: (row: Row) => void;
}) {
  const detailKey = row.id;
  const detailQuery = useQuery({
    queryKey: ["resource-detail", config.id, detailKey],
    queryFn: () => config.detail!(row),
    enabled: !!config.detail,
  });

  return (
    <div className="fixed inset-0 z-40 flex justify-end bg-overlay" onClick={onClose}>
      <aside
        role="dialog"
        aria-modal="true"
        aria-label={config.singular}
        onClick={(event) => event.stopPropagation()}
        className="flex h-full w-full max-w-lg flex-col border-l border-line bg-surface"
      >
        <header className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="text-[15px] font-semibold">{config.singular} details</h2>
          <IconButton icon="close" label="Close" onClick={onClose} />
        </header>
        <div className="flex-1 overflow-y-auto p-5">
          {detailQuery.isPending ? (
            <div className="space-y-3">
              {Array.from({ length: 8 }).map((_, index) => (
                <Skeleton key={index} className="h-8 w-full" />
              ))}
            </div>
          ) : detailQuery.isError ? (
            <p className="text-[13px] text-secondary">{String(detailQuery.error)}</p>
          ) : (
            <KeyValueList items={detailQuery.data ?? []} />
          )}
        </div>
        {config.update && (
          <footer className="border-t border-line px-5 py-3.5">
            <Button variant="primary" onClick={() => onEdit(row)}>
              Edit
            </Button>
          </footer>
        )}
      </aside>
    </div>
  );
}

function ResourceForm({
  config,
  mode,
  row,
  onClose,
  onSaved,
}: {
  config: ResourceConfig;
  mode: "create" | "edit";
  row?: Row;
  onClose: () => void;
  onSaved: () => void;
}) {
  const fields = (config.fields ?? []).filter((field) => mode === "create" || !field.editOnly);
  const [values, setValues] = useState<Record<string, unknown>>(() => {
    const initial: Record<string, unknown> = {};
    for (const field of fields) {
      initial[field.key] = row?.[field.key] ?? (field.kind === "switch" ? false : "");
    }
    return initial;
  });
  const [error, setError] = useState<string | null>(null);

  const save = useMutation({
    mutationFn: async () => {
      if (mode === "create" && config.create) {
        await config.create(values);
      } else if (mode === "edit" && config.update && row) {
        await config.update(row, values);
      }
    },
    onSuccess: onSaved,
    onError: (saveError) => setError(String(saveError)),
  });

  const setField = (key: string, value: unknown) =>
    setValues((current) => ({ ...current, [key]: value }));

  return (
    <Modal
      open
      title={`${mode === "create" ? "New" : "Edit"} ${config.singular}`}
      onClose={onClose}
      wide={fields.length > 4}
    >
      <form
        onSubmit={(event) => {
          event.preventDefault();
          save.mutate();
        }}
        className="grid grid-cols-1 gap-4 sm:grid-cols-2"
      >
        {fields.map((field) => (
          <FieldShell key={field.key} field={field} spanTwo={fields.length % 2 === 1 && field === fields.at(-1)}>
            <FieldInput
              field={field}
              value={values[field.key]}
              onChange={(value) => setField(field.key, value)}
            />
          </FieldShell>
        ))}
        {error && <p className="text-[12px] text-secondary sm:col-span-2">{error}</p>}
        <div className="flex justify-end gap-2 border-t border-line pt-4 sm:col-span-2">
          <Button type="button" variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={save.isPending}>
            {save.isPending ? "Saving…" : "Save"}
          </Button>
        </div>
      </form>
    </Modal>
  );
}

function FieldShell({
  field,
  spanTwo,
  children,
}: {
  field: FieldConfig;
  spanTwo: boolean;
  children: React.ReactNode;
}) {
  return (
    <div className={spanTwo ? "sm:col-span-2" : ""}>
      <Field label={field.label}>
        {children}
      </Field>
      {field.hint && <p className="mt-1 text-[11px] text-tertiary">{field.hint}</p>}
    </div>
  );
}

function FieldInput({
  field,
  value,
  onChange,
}: {
  field: FieldConfig;
  value: unknown;
  onChange: (value: unknown) => void;
}) {
  switch (field.kind) {
    case "switch":
      return (
        <div className="pt-1.5">
          <Switch checked={!!value} onChange={onChange} label={field.label} />
        </div>
      );
    case "textarea":
      return (
        <TextArea
          value={String(value ?? "")}
          placeholder={field.placeholder}
          onChange={(event) => onChange(event.target.value)}
        />
      );
    case "select":
      return (
        <SelectField
          value={String(value ?? "")}
          onChange={(event) => onChange(event.target.value)}
        >
          <option value="">—</option>
          {(field.options ?? []).map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </SelectField>
      );
    case "number":
      return (
        <TextField
          type="number"
          step="any"
          value={value === null || value === undefined ? "" : String(value)}
          placeholder={field.placeholder}
          onChange={(event) =>
            onChange(event.target.value === "" ? null : Number(event.target.value))
          }
        />
      );
    case "date":
      return (
        <TextField
          type="date"
          value={String(value ?? "")}
          onChange={(event) => onChange(event.target.value)}
        />
      );
    default:
      return (
        <TextField
          value={value === null || value === undefined ? "" : String(value)}
          required={field.required}
          placeholder={field.placeholder}
          onChange={(event) => onChange(event.target.value)}
        />
      );
  }
}

/** Small helper for status columns; booleans read as Active/Inactive. */
export function statusBadge(value: unknown): React.ReactNode {
  const normalizedBoolean =
    value === true ? "Active" : value === false ? "Inactive" : null;
  const text = normalizedBoolean ?? String(value ?? "—");
  const normalized = text.toLowerCase();
  const positive = ["active", "completed", "approved", "posted", "paid", "received", "true"];
  const muted = ["draft", "pending", "trialing", "open"];
  const tone = positive.includes(normalized)
    ? "emphasis"
    : muted.includes(normalized)
      ? "quiet"
      : "neutral";
  return <Badge tone={tone as "emphasis" | "quiet" | "neutral"}>{text}</Badge>;
}
