import { useRef, useState } from "react";
import { useMutation, useQueryClient } from "@tanstack/react-query";
import { rawRequest } from "@/lib/api";
import { tokenStore } from "@/lib/auth-tokens";
import { Button, Card, EmptyState, Toast, useToast } from "@/components/ui";
import { Icon } from "@/components/icons";

/**
 * Shared uploader for the multipart import flows (product Excel, weighing CSV):
 * upload -> preview -> commit, with the raw SDK escape hatch used for binary.
 */
export function ImportUploader({
  endpoint,
  title,
  hint,
  accept,
  commitLabel,
}: {
  endpoint: string;
  title: string;
  hint: string;
  accept: string;
  commitLabel: string;
}) {
  const inputRef = useRef<HTMLInputElement>(null);
  const [fileName, setFileName] = useState<string | null>(null);
  const [preview, setPreview] = useState<Record<string, unknown> | null>(null);
  const [toast, setToast, clearToast] = useToast();
  const queryClient = useQueryClient();

  const upload = useMutation({
    mutationFn: async (file: File) => {
      const form = new FormData();
      form.append("file", file);
      const response = await rawRequest("", tokenStore.access() ?? "", endpoint, {
        method: "POST",
        body: form,
      });
      if (!response.ok) {
        const payload = (await response.json().catch(() => ({}))) as { message?: string };
        throw new Error(payload.message ?? `Upload failed (${response.status})`);
      }
      return (await response.json()) as Record<string, unknown>;
    },
    onSuccess: (data) => {
      setPreview(data);
      setToast("File uploaded — review the preview before committing");
    },
  });

  const commit = useMutation({
    mutationFn: async () => {
      const importId = preview?.id ?? preview?.importId ?? preview?.batchId;
      const response = await rawRequest("", tokenStore.access() ?? "", `${endpoint}/${String(importId)}/commit`, {
        method: "POST",
      });
      if (!response.ok) {
        const payload = (await response.json().catch(() => ({}))) as { message?: string };
        throw new Error(payload.message ?? `Commit failed (${response.status})`);
      }
      return response.text();
    },
    onSuccess: () => {
      setPreview(null);
      setFileName(null);
      setToast(commitLabel);
      void queryClient.invalidateQueries();
    },
  });

  const summary = preview
    ? Object.entries(preview)
        .filter(([, value]) => typeof value !== "object")
        .slice(0, 8)
    : [];

  return (
    <div className="mx-auto w-full max-w-[720px] px-6 py-6">
      <header className="mb-6">
        <h1 className="text-[26px] font-bold tracking-tight">{title}</h1>
        <p className="mt-0.5 text-[13px] text-secondary">{hint}</p>
      </header>

      <Card>
        <div
          className="flex flex-col items-center justify-center gap-2 rounded-apple border border-dashed border-line-strong py-10 text-center"
          onClick={() => inputRef.current?.click()}
          role="button"
          tabIndex={0}
          onKeyDown={(event) => {
            if (event.key === "Enter") inputRef.current?.click();
          }}
        >
          <div className="flex h-10 w-10 items-center justify-center rounded-full bg-recessed text-tertiary">
            <Icon name="plus" size={18} />
          </div>
          <p className="text-[13px] font-medium">{fileName ?? "Click to choose a file"}</p>
          <p className="text-[11px] text-tertiary">{accept}</p>
          <input
            ref={inputRef}
            type="file"
            accept={accept}
            className="hidden"
            onChange={(event) => {
              const file = event.target.files?.[0];
              if (file) {
                setFileName(file.name);
                setPreview(null);
                upload.mutate(file);
              }
            }}
          />
        </div>

        {upload.isPending && <p className="mt-3 text-center text-[12px] text-secondary">Uploading…</p>}
        {upload.isError && (
          <p className="mt-3 text-center text-[12px] text-secondary">{String(upload.error)}</p>
        )}

        {preview && (
          <div className="mt-4 rounded-apple border border-line bg-recessed p-3">
            <p className="mb-2 text-[11px] font-medium uppercase tracking-wide text-tertiary">
              Preview
            </p>
            {summary.length === 0 ? (
              <EmptyState title="Nothing to preview" />
            ) : (
              <dl className="divide-y divide-line">
                {summary.map(([key, value]) => (
                  <div key={key} className="flex justify-between py-1.5 text-[13px]">
                    <dt className="text-secondary">{key}</dt>
                    <dd className="tabular font-medium">{String(value)}</dd>
                  </div>
                ))}
              </dl>
            )}
            <div className="mt-3 flex justify-end">
              <Button variant="primary" disabled={commit.isPending} onClick={() => commit.mutate()}>
                {commit.isPending ? "Committing…" : commitLabel}
              </Button>
            </div>
            {commit.isError && <p className="mt-2 text-[12px] text-secondary">{String(commit.error)}</p>}
          </div>
        )}
      </Card>

      <Toast message={toast} onDone={clearToast} />
    </div>
  );
}

export function ProductImportScreen() {
  return (
    <ImportUploader
      endpoint="/api/v1/products/import/preview"
      title="Product Import"
      hint="Upload the product Excel workbook, review the preview, then commit the import."
      accept=".xlsx,.xls"
      commitLabel="Import committed"
    />
  );
}

export function WeighingImportScreen() {
  return (
    <ImportUploader
      endpoint="/api/v1/weighing/import"
      title="Weighing Import"
      hint="Upload the comma-separated weighing scale export (CSV) to create weighing records."
      accept=".csv,.txt"
      commitLabel="Weighing records created"
    />
  );
}
