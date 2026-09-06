import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one, paged } from "@/lib/result";
import { money, dateTime } from "@/lib/format";
import {
  Badge,
  Button,
  EmptyState,
  KeyValueList,
  Skeleton,
  TextField,
} from "@/components/ui";

/** Customers: searchable list + detail slide-over with profile and addresses. */
export function CustomersScreen() {
  const [search, setSearch] = useState("");
  const [debounced, setDebounced] = useState("");
  const [selectedId, setSelectedId] = useState<number | null>(null);

  const list = useQuery({
    queryKey: ["customers", debounced],
    queryFn: async () =>
      paged(
        await api.GET("/api/v1/customers", {
          params: { query: { search: debounced || undefined, page: 0, size: 50 } },
        }),
      ),
  });

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-5">
        <h1 className="text-[26px] font-bold tracking-tight">Customers</h1>
        {list.data && (
          <p className="tabular mt-0.5 text-[12px] text-secondary">
            {list.data.totalElements ?? 0} records
          </p>
        )}
      </header>

      <Toolbar
        value={search}
        onChange={(value) => {
          setSearch(value);
          setTimeout(() => setDebounced(value), 250);
        }}
        placeholder="Search customers"
      />

      <div className="overflow-hidden rounded-apple-lg border border-line bg-surface">
        {list.isPending ? (
          <div className="space-y-3 p-4">
            {Array.from({ length: 8 }).map((_, index) => (
              <Skeleton key={index} className="h-9 w-full" />
            ))}
          </div>
        ) : !list.data || (list.data.content?.length ?? 0) === 0 ? (
          <EmptyState title="No customers found" hint="Adjust the search, or create one from the POS." />
        ) : (
          <table className="w-full text-[13px]">
            <thead>
              <tr className="border-b border-line text-left text-[11px] uppercase tracking-wide text-tertiary">
                <th className="px-4 py-2.5 font-medium">ID</th>
                <th className="px-4 py-2.5 font-medium">Code</th>
                <th className="px-4 py-2.5 font-medium">Name</th>
                <th className="px-4 py-2.5 font-medium">Phone</th>
                <th className="px-4 py-2.5 font-medium">Email</th>
                <th className="px-4 py-2.5 font-medium">Credit limit</th>
                <th className="w-10" />
              </tr>
            </thead>
            <tbody>
              {(list.data.content ?? []).map((customer) => (
                <tr
                  key={customer.id}
                  className="cursor-pointer border-b border-line/60 last:border-0 hover:bg-recessed"
                  onClick={() => setSelectedId(customer.id ?? null)}
                >
                  <td className="tabular px-4 py-2.5 text-secondary">{customer.id}</td>
                  <td className="px-4 py-2.5 font-medium">{customer.code}</td>
                  <td className="px-4 py-2.5">{customer.displayName ?? customer.legalName}</td>
                  <td className="px-4 py-2.5 text-secondary">{customer.phone ?? "—"}</td>
                  <td className="px-4 py-2.5 text-secondary">{customer.email ?? "—"}</td>
                  <td className="tabular px-4 py-2.5 text-right">{money(customer.creditLimit)}</td>
                  <td />
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </div>

      {selectedId !== null && (
        <CustomerDetail id={selectedId} onClose={() => setSelectedId(null)} />
      )}
    </div>
  );
}

function CustomerDetail({ id, onClose }: { id: number; onClose: () => void }) {
  const customer = useQuery({
    queryKey: ["customer", id],
    queryFn: async () => one(await api.GET("/api/v1/customers/{id}", { params: { path: { id } } })),
  });
  const addresses = useQuery({
    queryKey: ["customer-addresses", id],
    queryFn: async () =>
      one(
        await api.GET("/api/v1/customers/{customerId}/addresses", {
          params: { path: { customerId: id } },
        }),
      ),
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
          <h2 className="text-[15px] font-semibold">
            {customer.data?.displayName ?? customer.data?.legalName ?? "Customer"}
          </h2>
          <Button variant="ghost" onClick={onClose}>
            Close
          </Button>
        </header>
        <div className="flex-1 overflow-y-auto p-5">
          {customer.isPending ? (
            <div className="space-y-3">
              {Array.from({ length: 8 }).map((_, index) => (
                <Skeleton key={index} className="h-8 w-full" />
              ))}
            </div>
          ) : customer.data ? (
            <div className="space-y-6">
              <KeyValueList
                items={[
                  ["Code", customer.data.code ?? "—"],
                  ["Legal name", customer.data.legalName ?? "—"],
                  ["Display name", customer.data.displayName ?? "—"],
                  ["Tax number", customer.data.taxNumber ?? "—"],
                  ["Phone", customer.data.phone ?? "—"],
                  ["Email", customer.data.email ?? "—"],
                  ["Credit limit", money(customer.data.creditLimit)],
                  ["Credit days", String(customer.data.creditDays ?? "—")],
                  ["Status", <Badge tone={customer.data.active ? "emphasis" : "quiet"}>{customer.data.active ? "Active" : "Inactive"}</Badge>],
                  ["Updated", dateTime(customer.data.updatedAt ?? null)],
                ]}
              />
              <div>
                <h3 className="mb-2 text-[13px] font-semibold">Addresses</h3>
                {!addresses.data || addresses.data.length === 0 ? (
                  <p className="text-[12px] text-secondary">No addresses on file.</p>
                ) : (
                  <ul className="space-y-2">
                    {addresses.data.map((address) => (
                      <li
                        key={address.id}
                        className="rounded-apple border border-line px-3 py-2.5 text-[13px]"
                      >
                        <div className="flex items-center justify-between">
                          <span className="font-medium">{address.addressType ?? "Address"}</span>
                          {address.isDefault && <Badge tone="quiet">Default</Badge>}
                        </div>
                        <p className="mt-0.5 text-[12px] text-secondary">
                          {[address.line1, address.city].filter(Boolean).join(", ") || "—"}
                        </p>
                      </li>
                    ))}
                  </ul>
                )}
              </div>
            </div>
          ) : (
            <p className="text-[13px] text-secondary">{String(customer.error)}</p>
          )}
        </div>
      </aside>
    </div>
  );
}

function Toolbar({ value, onChange, placeholder }: { value: string; onChange: (value: string) => void; placeholder: string }) {
  return (
    <div className="mb-3 w-72">
      <TextField value={value} onChange={(event) => onChange(event.target.value)} placeholder={placeholder} />
    </div>
  );
}
