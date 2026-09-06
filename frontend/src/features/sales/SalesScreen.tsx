import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one, paged } from "@/lib/result";
import { money, dateTime } from "@/lib/format";
import { Button, EmptyState, KeyValueList, Skeleton, TextField } from "@/components/ui";
import { statusBadge } from "@/features/resources/ResourceScreen";

/** Sales: POS sale history with detail slide-over. */
export function SalesScreen() {
  const [search, setSearch] = useState("");
  const [debounced, setDebounced] = useState("");
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const list = useQuery({
    queryKey: ["sales", debounced],
    queryFn: async () =>
      paged(
        await api.GET("/api/v1/sales", {
          params: { query: { search: debounced || undefined, page: 0, size: 50 } },
        }),
      ),
  });

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-5">
        <h1 className="text-[26px] font-bold tracking-tight">Sales</h1>
        {list.data && (
          <p className="tabular mt-0.5 text-[12px] text-secondary">{list.data.totalElements ?? 0} records</p>
        )}
      </header>

      <div className="mb-3 w-72">
        <TextField
          value={search}
          onChange={(event) => {
            setSearch(event.target.value);
            setTimeout(() => setDebounced(event.target.value), 250);
          }}
          placeholder="Search sales"
        />
      </div>

      <div className="overflow-hidden rounded-apple-lg border border-line bg-surface">
        {list.isPending ? (
          <div className="space-y-3 p-4">
            {Array.from({ length: 8 }).map((_, index) => (
              <Skeleton key={index} className="h-9 w-full" />
            ))}
          </div>
        ) : !list.data || (list.data.content?.length ?? 0) === 0 ? (
          <EmptyState title="No sales found" hint="Completed POS sales appear here." />
        ) : (
          <table className="w-full text-[13px]">
            <thead>
              <tr className="border-b border-line text-left text-[11px] uppercase tracking-wide text-tertiary">
                <th className="px-4 py-2.5 font-medium">ID</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium">Created</th>
                <th className="w-10" />
              </tr>
            </thead>
            <tbody>
              {(list.data.content ?? []).map((sale) => (
                <tr
                  key={String((sale as Record<string, unknown>).id)}
                  className="cursor-pointer border-b border-line/60 last:border-0 hover:bg-recessed"
                  onClick={() => setSelectedId(Number(sale.id))}
                >
                  <td className="tabular px-4 py-2.5 font-medium">{String((sale as Record<string, unknown>).id)}</td>
                  <td className="px-4 py-2.5">{statusBadge((sale as Record<string, unknown>).status)}</td>
                  <td className="px-4 py-2.5 text-secondary">{dateTime(String((sale as Record<string, unknown>).createdAt ?? ""))}</td>
                  <td />
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {selectedId !== null && <SaleDetail id={selectedId} onClose={() => setSelectedId(null)} />}
    </div>
  );
}

type SaleRecord = Record<string, unknown>;

function SaleDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const sale = useQuery({
    queryKey: ["sale", id],
    queryFn: async () => one(await api.GET("/api/v1/sales/{id}", { params: { path: { id } } })) as Promise<SaleRecord>,
  });

  const lines = (sale.data?.lines ?? []) as {
    productName?: string;
    quantity?: number;
    unitPrice?: number;
    lineTotal?: number;
  }[];

  return (
    <div className="fixed inset-0 z-40 flex justify-end bg-overlay" onClick={onClose}>
      <aside
        role="dialog"
        aria-modal="true"
        onClick={(event) => event.stopPropagation()}
        className="flex h-full w-full max-w-lg flex-col border-l border-line bg-surface"
      >
        <header className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="text-[15px] font-semibold">Sale #{id}</h2>
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">
          {sale.isPending ? (
            <div className="space-y-3">
              {Array.from({ length: 8 }).map((_, index) => (
                <Skeleton key={index} className="h-8 w-full" />
              ))}
            </div>
          ) : sale.isError ? (
            <p className="text-[13px] text-secondary">{String(sale.error)}</p>
          ) : (
            <div className="space-y-6">
              <KeyValueList
                items={[
                  ["Status", statusBadge(sale.data?.status)],
                  ["Store", String(sale.data?.storeId ?? "—")],
                  ["Register", String(sale.data?.registerId ?? "—")],
                  ["Business date", String(sale.data?.businessDate ?? "—")],
                  ["Customer", String(sale.data?.customerId ?? "—")],
                  ["Subtotal", money(sale.data?.subtotal as number | undefined)],
                  ["Discount", money(sale.data?.discountAmount as number | undefined)],
                  ["Tax", money(sale.data?.taxAmount as number | undefined)],
                  ["Total", money(sale.data?.grandTotal as number | undefined)],
                ]}
              />
              {lines.length > 0 && (
                <div>
                  <h3 className="mb-2 text-[13px] font-semibold">Lines</h3>
                  <ul className="divide-y divide-line rounded-apple border border-line">
                    {lines.map((line, index) => (
                      <li key={index} className="flex items-center justify-between px-3 py-2.5 text-[13px]">
                        <span>{line.productName ?? `Product ${line.quantity ?? ""}`}</span>
                        <span className="tabular text-secondary">
                          {money(line.lineTotal ?? (line.quantity ?? 0) * (line.unitPrice ?? 0))}
                        </span>
                      </li>
                    ))}
                  </ul>
                </div>
              )}
            </div>
          )}
        </div>
      </aside>
    </div>
  );
}
