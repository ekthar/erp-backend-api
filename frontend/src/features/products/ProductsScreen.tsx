import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one, paged } from "@/lib/result";
import { dateTime } from "@/lib/format";
import { Badge, Button, EmptyState, KeyValueList, Skeleton, TextField } from "@/components/ui";

/** Products: searchable list + detail with identity, flags and timestamps. */
export function ProductsScreen() {
  const [search, setSearch] = useState("");
  const [debounced, setDebounced] = useState("");
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const list = useQuery({
    queryKey: ["products", debounced],
    queryFn: async () =>
      paged(
        await api.GET("/api/v1/products", {
          params: { query: { search: debounced || undefined, page: 0, size: 50 } },
        }),
      ),
  });

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-5">
        <h1 className="text-[26px] font-bold tracking-tight">Products</h1>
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
          placeholder="Search products"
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
          <EmptyState title="No products found" />
        ) : (
          <table className="w-full text-[13px]">
            <thead>
              <tr className="border-b border-line text-left text-[11px] uppercase tracking-wide text-tertiary">
                <th className="px-4 py-2.5 font-medium">SKU</th>
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Type</th>
                <th className="px-4 py-2.5 font-medium">Tracking</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="w-10" />
              </tr>
            </thead>
            <tbody>
              {(list.data.content ?? []).map((product) => (
                <tr
                  key={product.id}
                  className="cursor-pointer border-b border-line/60 last:border-0 hover:bg-recessed"
                  onClick={() => setSelectedId(product.id ?? null)}
                >
                  <td className="px-4 py-2.5 font-medium">{product.sku}</td>
                  <td className="px-4 py-2.5">{product.name}</td>
                  <td className="px-4 py-2.5 text-secondary">{product.productType}</td>
                  <td className="px-4 py-2.5">
                    <span className="flex gap-1">
                      {product.trackBatch && <Badge tone="quiet">Batch</Badge>}
                      {product.trackSerial && <Badge tone="quiet">Serial</Badge>}
                      {product.trackExpiry && <Badge tone="quiet">Expiry</Badge>}
                      {!product.trackBatch && !product.trackSerial && !product.trackExpiry && "—"}
                    </span>
                  </td>
                  <td className="px-4 py-2.5">
                    <Badge tone={product.isActive ? "emphasis" : "quiet"}>
                      {product.isActive ? "Active" : "Inactive"}
                    </Badge>
                  </td>
                  <td />
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {selectedId !== null && <ProductDetail id={selectedId} onClose={() => setSelectedId(null)} />}
    </div>
  );
}

function ProductDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const product = useQuery({
    queryKey: ["product", id],
    queryFn: async () => one(await api.GET("/api/v1/products/{id}", { params: { path: { id } } })),
  });

  return (
    <div className="fixed inset-0 z-40 flex justify-end bg-overlay" onClick={onClose}>
      <aside
        role="dialog"
        aria-modal="true"
        onClick={(event) => event.stopPropagation()}
        className="flex h-full w-full max-w-lg flex-col border-l border-line bg-surface"
      >
        <header className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="text-[15px] font-semibold">{product.data?.name ?? "Product"}</h2>
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">
          {product.isPending ? (
            <div className="space-y-3">
              {Array.from({ length: 8 }).map((_, index) => (
                <Skeleton key={index} className="h-8 w-full" />
              ))}
            </div>
          ) : product.data ? (
            <>
              <KeyValueList
                items={[
                  ["SKU", product.data.sku ?? "—"],
                  ["Name", product.data.name ?? "—"],
                  ["Description", product.data.description ?? "—"],
                  ["Type", product.data.productType ?? "—"],
                  ["Category id", String(product.data.categoryId ?? "—")],
                  ["Brand id", String(product.data.brandId ?? "—")],
                  ["Status", <Badge tone={product.data.isActive ? "emphasis" : "quiet"}>{product.data.isActive ? "Active" : "Inactive"}</Badge>],
                  ["Updated", dateTime(product.data.updatedAt ?? null)],
                ]}
              />
              <div className="mt-5 flex flex-wrap gap-1.5">
                {product.data.trackBatch && <Badge>Batch tracked</Badge>}
                {product.data.trackSerial && <Badge>Serial tracked</Badge>}
                {product.data.trackExpiry && <Badge>Expiry tracked</Badge>}
              </div>
            </>
          ) : (
            <p className="text-[13px] text-secondary">{String(product.error)}</p>
          )}
        </div>
      </aside>
    </div>
  );
}
