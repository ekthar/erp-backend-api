import { useQuery } from "@tanstack/react-query";
import { api } from "@/lib/api";
import { one } from "@/lib/result";
import { money, num } from "@/lib/format";
import { Card, Skeleton, StatTile } from "@/components/ui";
import { Badge } from "@/components/ui";

/** Dashboard stat tiles composed from the backend's report/dashboard aggregate. */
export function DashboardScreen() {
  const today = new Date();
  const from = new Date(today);
  from.setDate(from.getDate() - 7);

  const dashboard = useQuery({
    queryKey: ["dashboard", from.toISOString().slice(0, 10), today.toISOString().slice(0, 10)],
    queryFn: async () =>
      one(
        await api.GET("/api/v1/reports/dashboard", {
          params: { query: { from: from.toISOString().slice(0, 10), to: today.toISOString().slice(0, 10) } },
        }),
      ),
  });

  const sales = dashboard.data?.sales;
  const inventory = dashboard.data?.inventory;
  const tax = dashboard.data?.tax;
  const paymentMix = dashboard.data?.payments ?? [];

  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <header className="mb-6">
        <h1 className="text-[26px] font-bold tracking-tight">Dashboard</h1>
        <p className="mt-0.5 text-[13px] text-secondary">Last 7 days at a glance</p>
      </header>

      {dashboard.isPending ? (
        <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
          {Array.from({ length: 4 }).map((_, index) => (
            <Skeleton key={index} className="h-24 rounded-apple-lg" />
          ))}
        </div>
      ) : dashboard.isError ? (
        <Card>
          <p className="py-6 text-center text-[13px] text-secondary">
            Dashboard data could not be loaded: {String(dashboard.error)}
          </p>
        </Card>
      ) : (
        <div className="space-y-5">
          <div className="grid grid-cols-1 gap-3 sm:grid-cols-2 lg:grid-cols-4">
            <StatTile
              label="Sales"
              value={num(sales?.saleCount ?? 0)}
              hint={`${money(sales?.total)} total`}
            />
            <StatTile label="Subtotal" value={money(sales?.subtotal)} hint={`Tax ${money(sales?.tax)}`} />
            <StatTile
              label="Low stock"
              value={num(inventory?.lowStockCount ?? 0)}
              hint={`${num(inventory?.productCount ?? 0)} products tracked`}
            />
            <StatTile
              label="GST collected"
              value={money(tax?.taxAmount)}
              hint={`${num(tax?.documentCount ?? 0)} documents`}
            />
          </div>

          <div className="grid grid-cols-1 gap-5 lg:grid-cols-2">
            <Card title="Payment mix">
              {paymentMix.length === 0 ? (
                <p className="py-4 text-center text-[13px] text-secondary">No payments in this window.</p>
              ) : (
                <ul className="divide-y divide-line">
                  {paymentMix.map((entry: { paymentMethod?: string; transactionCount?: number; amount?: number }) => (
                    <li key={entry.paymentMethod} className="flex items-center justify-between py-2.5">
                      <span className="text-[13px]">{entry.paymentMethod ?? "—"}</span>
                      <span className="flex items-center gap-3">
                        <span className="tabular text-[12px] text-secondary">
                          {num(entry.transactionCount ?? 0)} txn
                        </span>
                        <span className="tabular text-[13px] font-medium">{money(entry.amount)}</span>
                      </span>
                    </li>
                  ))}
                </ul>
              )}
            </Card>

            <Card title="Inventory">
              <div className="grid grid-cols-3 gap-3 pt-1">
                <MiniStat label="Quantity" value={num(inventory?.quantity ?? 0)} />
                <MiniStat label="Reserved" value={num(inventory?.reservedQuantity ?? 0)} />
                <MiniStat label="Expiring" value={num(inventory?.expiringBatchCount ?? 0)} />
              </div>
              <p className="mt-4 flex items-center gap-2 text-[12px] text-secondary">
                <Badge tone="quiet">Low stock</Badge> {num(inventory?.lowStockCount ?? 0)} products
                need reordering
              </p>
            </Card>
          </div>
        </div>
      )}
    </div>
  );
}

function MiniStat({ label, value }: { label: string; value: string }) {
  return (
    <div className="rounded-apple border border-line bg-recessed px-3 py-2.5 text-center">
      <p className="tabular text-[16px] font-semibold">{value}</p>
      <p className="mt-0.5 text-[11px] text-tertiary">{label}</p>
    </div>
  );
}
