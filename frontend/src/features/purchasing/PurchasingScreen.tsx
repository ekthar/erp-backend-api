import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one, paged } from "@/lib/result";
import { dateTime, money } from "@/lib/format";
import {
  Button,
  EmptyState,
  Field,
  KeyValueList,
  Modal,
  Skeleton,
  TextField,
  Toast,
  useToast,
} from "@/components/ui";
import { statusBadge } from "@/features/resources/ResourceScreen";
import { Icon } from "@/components/icons";

/**
 * Purchasing: goods receipts and purchase invoices across the order lifecycle.
 * The contract exposes create/approve/receive/invoice mutations plus receipt and
 * invoice lists, so this screen lists those and drives lifecycle actions from the
 * order detail sheet.
 */
export function PurchasingScreen() {
  const [selectedOrderId, setSelectedOrderId] = useState<number | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [toast, setToast, clearToast] = useToast();
  const queryClient = useQueryClient();

  const receipts = useQuery({
    queryKey: ["purchasing-receipts"],
    queryFn: async () =>
      paged(await api.GET("/api/v1/purchasing/receipts", { params: { query: { page: 0, size: 50 } } })),
  });

  const invoices = useQuery({
    queryKey: ["purchasing-invoices"],
    queryFn: async () =>
      paged(await api.GET("/api/v1/purchasing/invoices", { params: { query: { page: 0, size: 20 } } })),
  });

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-5 flex items-end justify-between">
        <div>
          <h1 className="text-[26px] font-bold tracking-tight">Purchasing</h1>
          <p className="mt-0.5 text-[13px] text-secondary">
            Goods receipts and purchase invoices across the order lifecycle
          </p>
        </div>
        <Button variant="primary" icon="plus" onClick={() => setCreateOpen(true)}>
          New order
        </Button>
      </header>

      <div className="overflow-hidden rounded-apple-lg border border-line bg-surface">
        {receipts.isPending ? (
          <div className="space-y-3 p-4">
            {Array.from({ length: 6 }).map((_, index) => (
              <Skeleton key={index} className="h-9 w-full" />
            ))}
          </div>
        ) : !receipts.data || (receipts.data.content?.length ?? 0) === 0 ? (
          <EmptyState
            title="No receipts yet"
            hint="Create a purchase order to start the receiving workflow."
          />
        ) : (
          <table className="w-full text-[13px]">
            <thead>
              <tr className="border-b border-line text-left text-[11px] uppercase tracking-wide text-tertiary">
                <th className="px-4 py-2.5 font-medium">Receipt</th>
                <th className="px-4 py-2.5 font-medium">Purchase order</th>
                <th className="px-4 py-2.5 font-medium">Supplier</th>
                <th className="px-4 py-2.5 font-medium">Status</th>
                <th className="px-4 py-2.5 font-medium">Received</th>
                <th className="w-10" />
              </tr>
            </thead>
            <tbody>
              {(receipts.data.content ?? []).map((receipt: Record<string, unknown>) => (
                <tr
                  key={String(receipt.id)}
                  className="cursor-pointer border-b border-line/60 last:border-0 hover:bg-recessed"
                  onClick={() => setSelectedOrderId(Number(receipt.purchaseOrderId))}
                >
                  <td className="tabular px-4 py-2.5 font-medium">
                    {String(receipt.receiptNo ?? receipt.id)}
                  </td>
                  <td className="tabular px-4 py-2.5">{String(receipt.purchaseOrderId ?? "—")}</td>
                  <td className="tabular px-4 py-2.5">{String(receipt.supplierId ?? "—")}</td>
                  <td className="px-4 py-2.5">{statusBadge(receipt.status)}</td>
                  <td className="px-4 py-2.5 text-secondary">
                    {dateTime(String(receipt.receivedAt ?? ""))}
                  </td>
                  <td />
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {invoices.data && (invoices.data.content?.length ?? 0) > 0 && (
        <section className="mt-6">
          <h2 className="mb-2 text-[13px] font-semibold">Recent purchase invoices</h2>
          <ul className="divide-y divide-line rounded-apple-lg border border-line bg-surface">
            {(invoices.data.content ?? [])
              .slice(0, 6)
              .map((invoice: Record<string, unknown>) => (
                <li
                  key={String(invoice.id)}
                  className="flex items-center justify-between px-4 py-2.5 text-[13px]"
                >
                  <span className="font-medium">
                    {String(invoice.invoiceNo ?? `Invoice ${invoice.id}`)}
                  </span>
                  <span className="flex items-center gap-3 text-secondary">
                    {statusBadge(invoice.status)}
                    <span className="tabular">{money(invoice.grandTotal as number | undefined)}</span>
                  </span>
                </li>
              ))}
          </ul>
        </section>
      )}

      {selectedOrderId !== null && (
        <OrderDetail
          id={selectedOrderId}
          onClose={() => setSelectedOrderId(null)}
          onChanged={() => {
            void queryClient.invalidateQueries({ queryKey: ["purchasing-receipts"] });
            setToast("Purchase order updated");
          }}
        />
      )}

      <CreateOrderModal
        open={createOpen}
        onClose={() => setCreateOpen(false)}
        onCreated={() => {
          setCreateOpen(false);
          void queryClient.invalidateQueries({ queryKey: ["purchasing-receipts"] });
          setToast("Purchase order created");
        }}
      />

      <Toast message={toast} onDone={clearToast} />
    </div>
  );
}

function OrderDetail({
  id,
  onClose,
  onChanged,
}: {
  id: number;
  onClose: () => void;
  onChanged: () => void;
}) {
  const order = useQuery({
    queryKey: ["purchase-order", id],
    queryFn: async () =>
      one(await api.GET("/api/v1/purchasing/purchase-orders/{id}", { params: { path: { id } } })),
  });

  const approve = useMutation({
    mutationFn: async () =>
      one(
        await api.POST("/api/v1/purchasing/purchase-orders/{id}/approve", {
          params: { path: { id } },
        }),
      ),
    onSuccess: onChanged,
  });

  const lines = (order.data?.lines ?? []) as {
    id?: number;
    productId?: number;
    orderedQty?: number;
    receivedQty?: number;
    unitCost?: number;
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
          <h2 className="text-[15px] font-semibold">Purchase order #{id}</h2>
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">
          {order.isPending ? (
            <div className="space-y-3">
              {Array.from({ length: 6 }).map((_, index) => (
                <Skeleton key={index} className="h-8 w-full" />
              ))}
            </div>
          ) : order.isError ? (
            <p className="text-[13px] text-secondary">{String(order.error)}</p>
          ) : (
            <div className="space-y-6">
              <KeyValueList
                items={[
                  ["Status", statusBadge(order.data.status)],
                  ["Store", String(order.data.storeId ?? "—")],
                  ["Supplier", String(order.data.supplierId ?? "—")],
                  ["Warehouse", String(order.data.warehouseId ?? "—")],
                ]}
              />
              <div>
                <h3 className="mb-2 text-[13px] font-semibold">Lines</h3>
                <ul className="divide-y divide-line rounded-apple border border-line">
                  {lines.map((line, index) => (
                    <li
                      key={line.id ?? index}
                      className="flex items-center justify-between px-3 py-2.5 text-[13px]"
                    >
                      <span>Product {line.productId}</span>
                      <span className="tabular text-secondary">
                        {line.receivedQty ?? 0} / {line.orderedQty ?? 0}
                      </span>
                    </li>
                  ))}
                </ul>
              </div>
            </div>
          )}
        </div>
        {String(order.data?.status) === "DRAFT" && (
          <footer className="border-t border-line px-5 py-3.5">
            <Button variant="primary" disabled={approve.isPending} onClick={() => approve.mutate()}>
              <Icon name="check" size={15} /> {approve.isPending ? "Approving…" : "Approve order"}
            </Button>
            {approve.isError && (
              <p className="mt-2 text-[12px] text-secondary">{String(approve.error)}</p>
            )}
          </footer>
        )}
      </aside>
    </div>
  );
}

function CreateOrderModal({
  open,
  onClose,
  onCreated,
}: {
  open: boolean;
  onClose: () => void;
  onCreated: () => void;
}) {
  const [storeId, setStoreId] = useState("");
  const [supplierId, setSupplierId] = useState("");
  const [warehouseId, setWarehouseId] = useState("");
  const [productId, setProductId] = useState("");
  const [quantity, setQuantity] = useState("");
  const [unitCost, setUnitCost] = useState("");
  const [error, setError] = useState<string | null>(null);

  const create = useMutation({
    mutationFn: async () => {
      await one(
        await api.POST("/api/v1/purchasing/purchase-orders", {
          body: {
            storeId: Number(storeId),
            supplierId: Number(supplierId),
            warehouseId: Number(warehouseId),
            orderDate: new Date().toISOString().slice(0, 10),
            lines: [
              {
                productId: Number(productId),
                productUnitId: Number(productId),
                quantity: Number(quantity),
                unitCost: Number(unitCost),
              },
            ],
          },
        }),
      );
    },
    onSuccess: onCreated,
    onError: (createError) => setError(String(createError)),
  });

  return (
    <Modal open={open} title="New purchase order" onClose={onClose}>
      <form
        onSubmit={(event) => {
          event.preventDefault();
          create.mutate();
        }}
        className="space-y-4"
      >
        <Field label="Store id">
          <TextField type="number" value={storeId} onChange={(e) => setStoreId(e.target.value)} required />
        </Field>
        <Field label="Supplier id">
          <TextField
            type="number"
            value={supplierId}
            onChange={(e) => setSupplierId(e.target.value)}
            required
          />
        </Field>
        <Field label="Warehouse id">
          <TextField
            type="number"
            value={warehouseId}
            onChange={(e) => setWarehouseId(e.target.value)}
            required
          />
        </Field>
        <div className="grid grid-cols-3 gap-3">
          <Field label="Product id">
            <TextField
              type="number"
              value={productId}
              onChange={(e) => setProductId(e.target.value)}
              required
            />
          </Field>
          <Field label="Quantity">
            <TextField
              type="number"
              step="any"
              value={quantity}
              onChange={(e) => setQuantity(e.target.value)}
              required
            />
          </Field>
          <Field label="Unit cost">
            <TextField
              type="number"
              step="any"
              value={unitCost}
              onChange={(e) => setUnitCost(e.target.value)}
              required
            />
          </Field>
        </div>
        <p className="text-[11px] text-tertiary">
          The unit id defaults to the product id for the first line; adjust after creation if the
          product uses a different base unit.
        </p>
        {error && <p className="text-[12px] text-secondary">{error}</p>}
        <div className="flex justify-end gap-2 border-t border-line pt-4">
          <Button type="button" variant="ghost" onClick={onClose}>
            Cancel
          </Button>
          <Button type="submit" variant="primary" disabled={create.isPending}>
            {create.isPending ? "Creating…" : "Create order"}
          </Button>
        </div>
      </form>
    </Modal>
  );
}
