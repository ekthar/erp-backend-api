import { useState, type ReactNode } from "react";
import { NavLink, useNavigate } from "react-router";
import { useAuth } from "@/lib/auth";
import { useTheme } from "@/lib/theme";
import { Icon, type IconName } from "@/components/icons";
import { IconButton, SegmentedControl, Skeleton } from "@/components/ui";
import { initials } from "@/lib/format";

interface NavItem {
  id: string;
  label: string;
  icon: IconName;
  path: string;
  permission?: string;
}

interface NavGroup {
  id: string;
  label: string;
  items: NavItem[];
}

const NAV: NavGroup[] = [
  {
    id: "overview",
    label: "Overview",
    items: [
      { id: "dashboard", label: "Dashboard", icon: "dashboard", path: "/" },
    ],
  },
  {
    id: "sales",
    label: "Sales",
    items: [
      { id: "sales", label: "Sales", icon: "sale", path: "/sales", permission: "sales:read" },
      { id: "customers", label: "Customers", icon: "customers", path: "/customers", permission: "customers:read" },
      { id: "coupons", label: "Coupons", icon: "coupon", path: "/coupons", permission: "coupons:read" },
      {
        id: "promotions",
        label: "Promotions",
        icon: "promotion",
        path: "/promotions",
        permission: "promotions:read",
      },
    ],
  },
  {
    id: "catalog",
    label: "Catalog",
    items: [
      { id: "products", label: "Products", icon: "product", path: "/products", permission: "products:read" },
      { id: "brands", label: "Brands", icon: "product", path: "/brands", permission: "brands:read" },
      {
        id: "categories",
        label: "Categories",
        icon: "product",
        path: "/categories",
        permission: "categories:read",
      },
      { id: "units", label: "Units", icon: "product", path: "/units", permission: "units:read" },
    ],
  },
  {
    id: "purchasing",
    label: "Purchasing",
    items: [
      {
        id: "purchasing",
        label: "Purchase Orders",
        icon: "purchasing",
        path: "/purchasing",
        permission: "purchase-orders:read",
      },
      {
        id: "suppliers",
        label: "Suppliers",
        icon: "organization",
        path: "/suppliers",
        permission: "suppliers:read",
      },
    ],
  },
  {
    id: "inventory",
    label: "Inventory",
    items: [
      {
        id: "warehouses",
        label: "Warehouses",
        icon: "inventory",
        path: "/warehouses",
        permission: "warehouses:read",
      },
      {
        id: "stock-adjustments",
        label: "Adjustments",
        icon: "inventory",
        path: "/stock-adjustments",
        permission: "stock-adjustments:read",
      },
      {
        id: "stock-transfers",
        label: "Transfers",
        icon: "inventory",
        path: "/stock-transfers",
        permission: "stock-transfers:read",
      },
      { id: "weighing", label: "Weighing", icon: "weighing", path: "/weighing", permission: "weighing:read" },
      { id: "product-import", label: "Product Import", icon: "product", path: "/imports/product" },
      { id: "weighing-import", label: "Weighing Import", icon: "weighing", path: "/imports/weighing" },
    ],
  },
  {
    id: "money",
    label: "Money",
    items: [
      {
        id: "payment-methods",
        label: "Payment Methods",
        icon: "payment",
        path: "/payment-methods",
        permission: "payment-methods:read",
      },
      { id: "payments", label: "Payments", icon: "payment", path: "/payments", permission: "payments:read" },
      { id: "refunds", label: "Refunds", icon: "payment", path: "/refunds", permission: "refunds:read" },
      {
        id: "payment-transactions",
        label: "Transactions",
        icon: "payment",
        path: "/payment-transactions",
        permission: "payment-transactions:read",
      },
      {
        id: "accounting/accounts",
        label: "Chart of Accounts",
        icon: "accounting",
        path: "/accounting/accounts",
        permission: "accounting:read",
      },
      {
        id: "accounting/account-groups",
        label: "Account Groups",
        icon: "accounting",
        path: "/accounting/account-groups",
        permission: "accounting:read",
      },
      {
        id: "accounting/journal-entries",
        label: "Journal Entries",
        icon: "accounting",
        path: "/accounting/journal-entries",
        permission: "accounting:read",
      },
    ],
  },
  {
    id: "tax",
    label: "Tax",
    items: [
      {
        id: "tax-categories",
        label: "Tax Categories",
        icon: "tax",
        path: "/tax-categories",
        permission: "tax:read",
      },
    ],
  },
  {
    id: "operations",
    label: "Operations",
    items: [
      { id: "tasks", label: "Tasks", icon: "task", path: "/tasks", permission: "tasks:access" },
      {
        id: "subscriptions",
        label: "Event Subscriptions",
        icon: "sync",
        path: "/subscriptions",
        permission: "subscriptions:access",
      },
    ],
  },
  {
    id: "admin",
    label: "Administration",
    items: [
      {
        id: "users",
        label: "Users",
        icon: "user",
        path: "/users",
        permission: "users:read",
      },
      { id: "stores", label: "Stores", icon: "store", path: "/stores", permission: "stores:read" },
      {
        id: "organizations",
        label: "Organizations",
        icon: "organization",
        path: "/organizations",
        permission: "organizations:read",
      },
      { id: "licenses", label: "Licenses", icon: "license", path: "/licenses", permission: "licenses:read" },
      {
        id: "system-configs",
        label: "System Configs",
        icon: "config",
        path: "/system-configs",
        permission: "system-configs:read",
      },
    ],
  },
];

export function AppShell({ children }: { children: ReactNode }) {
  const { user, can, signOut } = useAuth();
  const { preference, setTheme, isDark } = useTheme();
  const navigate = useNavigate();

  return (
    <div className="flex min-h-screen">
      <aside className="frost fixed inset-y-0 left-0 z-30 flex w-56 flex-col border-r border-line">
        <div className="flex items-center gap-2 px-4 py-4">
          <div className="flex h-7 w-7 items-center justify-center rounded-[7px] bg-invert text-[12px] font-bold text-invert-text">
            R
          </div>
          <span className="text-[14px] font-semibold tracking-tight">Ruledbook</span>
        </div>
        <nav className="flex-1 overflow-y-auto px-2 pb-4">
          {NAV.map((group) => {
            const visible = group.items.filter(
              (item) => !item.permission || can(item.permission),
            );
            if (visible.length === 0) return null;
            return (
              <div key={group.id} className="mb-4">
                <p className="px-3 pb-1 text-[10px] font-semibold uppercase tracking-wider text-tertiary">
                  {group.label}
                </p>
                {visible.map((item) => (
                  <NavLink
                    key={item.id}
                    to={item.path}
                    end={item.path === "/"}
                    className={({ isActive }) =>
                      `mb-0.5 flex h-8 items-center gap-2.5 rounded-[8px] px-3 text-[13px] transition-colors duration-100 ${
                        isActive
                          ? "bg-fill font-medium text-text"
                          : "text-secondary hover:bg-fill/60 hover:text-text"
                      }`
                    }
                  >
                    <Icon name={item.icon} size={16} className="shrink-0" />
                    {item.label}
                  </NavLink>
                ))}
              </div>
            );
          })}
        </nav>
      </aside>

      <div className="ml-56 flex min-h-screen flex-1 flex-col">
        <header className="frost sticky top-0 z-20 flex h-12 items-center justify-between border-b border-line px-6">
          <div className="w-40" />
          <div className="flex items-center gap-2">
            <SegmentedControl
              options={[
                { id: "light", label: "Light" },
                { id: "dark", label: "Dark" },
                { id: "auto", label: "Auto" },
              ]}
              value={preference}
              onChange={setTheme}
            />
            <IconButton
              icon={isDark ? "sun" : "moon"}
              label="Toggle dark mode"
              onClick={() => setTheme(isDark ? "light" : "dark")}
            />
            <UserMenu
              displayName={initials(String(user?.userId ?? ""))}
              onLogout={async () => {
                await signOut();
                navigate("/login");
              }}
            />
          </div>
        </header>
        <main className="flex-1">{children}</main>
      </div>
    </div>
  );
}

function UserMenu({ displayName, onLogout }: { displayName: string; onLogout: () => void }) {
  const { user } = useAuth();
  const [open, setOpen] = useState(false);
  return (
    <div className="relative">
      <button
        onClick={() => setOpen(!open)}
        className="flex h-8 w-8 items-center justify-center rounded-full border border-line-strong bg-recessed text-[11px] font-semibold text-secondary"
        aria-label="Account menu"
      >
        {displayName}
      </button>
      {open && (
        <>
          <div className="fixed inset-0 z-10" onClick={() => setOpen(false)} />
          <div className="absolute right-0 top-10 z-20 w-56 rounded-apple border border-line bg-surface p-1.5 shadow-[var(--shadow)]">
            <div className="px-3 py-2">
              <p className="text-[13px] font-medium">User #{user?.userId ?? "—"}</p>
              <p className="text-[11px] text-secondary">Organization #{user?.organizationId ?? "—"}</p>
            </div>
            <div className="my-1 border-t border-line" />
            <p className="max-h-40 overflow-y-auto px-3 py-1.5 text-[11px] leading-relaxed text-tertiary">
              {user?.roles?.join(", ") || "No roles"}
            </p>
            <div className="my-1 border-t border-line" />
            <button
              onClick={onLogout}
              className="flex h-8 w-full items-center gap-2 rounded-[8px] px-3 text-[13px] text-secondary hover:bg-fill hover:text-text"
            >
              <Icon name="logout" size={15} /> Sign out
            </button>
          </div>
        </>
      )}
    </div>
  );
}

export function PageSkeleton() {
  return (
    <div className="mx-auto w-full max-w-[1100px] px-6 py-6">
      <Skeleton className="mb-5 h-8 w-56" />
      <Skeleton className="mb-3 h-9 w-72" />
      <div className="space-y-2">
        {Array.from({ length: 10 }).map((_, index) => (
          <Skeleton key={index} className="h-10 w-full" />
        ))}
      </div>
    </div>
  );
}

export function RequirePermission({
  permission,
  children,
}: {
  permission?: string;
  children: ReactNode;
}) {
  const { can, loading } = useAuth();
  if (loading) return <PageSkeleton />;
  if (permission && !can(permission)) {
    return (
      <div className="mx-auto max-w-md px-6 py-20 text-center">
        <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-full bg-recessed text-tertiary">
          <Icon name="warning" size={22} />
        </div>
        <h2 className="mt-3 text-[16px] font-semibold">No access</h2>
        <p className="mt-1 text-[13px] text-secondary">
          Your role does not include the <code className="text-[12px]">{permission}</code>{" "}
          permission.
        </p>
      </div>
    );
  }
  return <>{children}</>;
}
