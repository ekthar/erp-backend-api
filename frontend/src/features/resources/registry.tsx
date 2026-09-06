import { api } from "@/lib/api";
import { one, paged } from "@/lib/result";
import { money, num, ago } from "@/lib/format";
import { statusBadge, type ResourceConfig } from "./ResourceScreen";
import type { Column, Row } from "./types";

const PAGE = { page: 0, size: 20 };

function cols(...columns: Column[]): Column[] {
  return columns;
}

const idCol: Column = { key: "id", label: "ID" };
const createdCol: Column = {
  key: "createdAt",
  label: "Created",
  render: (row: Row) => ago(row.createdAt as string | null),
};

/* Each config is a thin binding: endpoint + columns + (where obvious) form fields.
   The SDK types every call at the config site, so contract drift fails the build. */
export const resourceConfigs: Record<string, ResourceConfig> = {
  suppliers: {
    id: "suppliers",
    title: "Suppliers",
    singular: "Supplier",
    permission: "suppliers:read",
    searchable: true,
    list: async (q) =>
      paged(
        await api.GET("/api/v1/suppliers", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "legalName", label: "Legal name" },
      { key: "phone", label: "Phone" },
      { key: "email", label: "Email" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
  },

  brands: {
    id: "brands",
    title: "Brands",
    singular: "Brand",
    permission: "brands:read",
    list: async (q) =>
      paged(await api.GET("/api/v1/brands", { params: { query: { search: q.search, page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "name", label: "Name" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
    create: async (values) => {
      await one(
        await api.POST("/api/v1/brands", {
          body: { name: String(values.name ?? ""), isActive: Boolean(values.active ?? true) },
        }),
      );
    },
    update: async (row, values) => {
      await one(
        await api.PUT("/api/v1/brands/{id}", {
          params: { path: { id: Number(row.id) } },
          body: {
            name: String(values.name ?? row.name ?? ""),
            isActive: Boolean(values.active ?? row.active ?? true),
            expectedVersion: Number(row.version ?? 0),
          },
        }),
      );
    },
    fields: [
      { key: "name", label: "Name", kind: "text", required: true },
      { key: "active", label: "Active", kind: "switch" },
    ],
  },

  categories: {
    id: "categories",
    title: "Categories",
    singular: "Category",
    permission: "categories:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/categories", { params: { query: { search: q.search, page: q.page, size: q.size } } }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "parentId", label: "Parent" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
    fields: [
      { key: "code", label: "Code", kind: "text", required: true },
      { key: "name", label: "Name", kind: "text", required: true },
      { key: "parentId", label: "Parent category id", kind: "number" },
      { key: "active", label: "Active", kind: "switch" },
    ],
  },

  units: {
    id: "units",
    title: "Units",
    singular: "Unit",
    permission: "units:read",
    list: async (q) =>
      paged(await api.GET("/api/v1/units", { params: { query: { search: q.search, page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "decimalScale", label: "Decimals", align: "right" },
      createdCol,
    ),
    fields: [
      { key: "code", label: "Code", kind: "text", required: true },
      { key: "name", label: "Name", kind: "text", required: true },
      { key: "decimalScale", label: "Decimal scale", kind: "number" },
    ],
  },

  warehouses: {
    id: "warehouses",
    title: "Warehouses",
    singular: "Warehouse",
    permission: "warehouses:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/warehouses", { params: { query: { search: q.search, page: q.page, size: q.size } } }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "storeId", label: "Store" },
      { key: "isStockWarehouse", label: "Stock", render: (r) => statusBadge(r.isStockWarehouse) },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
  },


  stockAdjustments: {
    id: "stock-adjustments",
    title: "Stock Adjustments",
    singular: "Adjustment",
    permission: "stock-adjustments:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/stock-adjustments", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "adjustmentNo", label: "Number" },
      { key: "warehouseId", label: "Warehouse" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  stockTransfers: {
    id: "stock-transfers",
    title: "Stock Transfers",
    singular: "Transfer",
    permission: "stock-transfers:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/stock-transfers", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "transferNo", label: "Number" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  paymentMethods: {
    id: "payment-methods",
    title: "Payment Methods",
    singular: "Payment method",
    permission: "payment-methods:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/payment-methods", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "methodType", label: "Type" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
    fields: [
      { key: "code", label: "Code", kind: "text", required: true },
      { key: "name", label: "Name", kind: "text", required: true },
      {
        key: "methodType",
        label: "Type",
        kind: "select",
        options: [
          { value: "CASH", label: "Cash" },
          { value: "CARD", label: "Card" },
          { value: "UPI", label: "UPI" },
          { value: "BANK", label: "Bank" },
        ],
      },
      { key: "active", label: "Active", kind: "switch" },
    ],
  },

  payments: {
    id: "payments",
    title: "Payments",
    singular: "Payment",
    permission: "payments:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/payments", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "saleId", label: "Sale" },
      { key: "amount", label: "Amount", align: "right", render: (r) => money(r.amount as number) },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  refunds: {
    id: "refunds",
    title: "Refunds",
    singular: "Refund",
    permission: "refunds:read",
    list: async (q) =>
      paged(await api.GET("/api/v1/refunds", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "saleId", label: "Sale" },
      { key: "amount", label: "Amount", align: "right", render: (r) => money(r.amount as number) },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  paymentTransactions: {
    id: "payment-transactions",
    title: "Payment Transactions",
    singular: "Transaction",
    permission: "payment-transactions:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/payment-transactions", { params: { query: { page: q.page, size: q.size } } }),
      ),
    columns: cols(
      idCol,
      { key: "paymentId", label: "Payment" },
      { key: "provider", label: "Provider" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  promotions: {
    id: "promotions",
    title: "Promotions",
    singular: "Promotion",
    permission: "promotions:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/promotions", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "promotionType", label: "Type" },
      { key: "priority", label: "Priority", align: "right" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
  },

  coupons: {
    id: "coupons",
    title: "Coupons",
    singular: "Coupon",
    permission: "coupons:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/coupons", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "promotionId", label: "Promotion" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
    fields: [
      { key: "code", label: "Code", kind: "text", required: true },
      { key: "promotionId", label: "Linked promotion id", kind: "number" },
      { key: "validFrom", label: "Valid from", kind: "date" },
      { key: "validTo", label: "Valid to", kind: "date" },
    ],
  },

  employees: {
    id: "employees",
    title: "Employees",
    singular: "Employee",
    permission: "employees:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/employees", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "phone", label: "Phone" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
  },

  stores: {
    id: "stores",
    title: "Stores",
    singular: "Store",
    permission: "stores:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/stores", { params: { query: { search: q.search, page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "gstin", label: "GSTIN" },
      { key: "isActive", label: "Status", render: (r) => statusBadge(r.isActive) },
      createdCol,
    ),
  },

  users: {
    id: "users",
    title: "Users",
    singular: "User",
    permission: "users:read",
    searchable: true,
    list: async (q) =>
      paged(await api.GET("/api/v1/users", { params: { query: { search: q.search, page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "username", label: "Username" },
      { key: "email", label: "Email" },
      { key: "phoneNumber", label: "Phone" },
      { key: "isActive", label: "Status", render: (r) => statusBadge(r.isActive) },
      createdCol,
    ),
  },

  organizations: {
    id: "organizations",
    title: "Organizations",
    singular: "Organization",
    permission: "organizations:read",
    searchable: true,
    list: async (q) =>
      paged(
        await api.GET("/api/v1/organizations", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "baseCurrency", label: "Currency" },
      { key: "isActive", label: "Status", render: (r) => statusBadge(r.isActive) },
      createdCol,
    ),
  },




  tasks: {
    id: "tasks",
    title: "Notification Tasks",
    singular: "Task",
    permission: "tasks:access",
    list: async (q) =>
      paged(await api.GET("/api/v1/tasks", { params: { query: { page: q.page, size: q.size } } })),
    columns: cols(
      idCol,
      { key: "taskId", label: "Task" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
      createdCol,
    ),
  },

  eventSubscriptions: {
    id: "subscriptions",
    title: "Event Subscriptions",
    singular: "Subscription",
    permission: "subscriptions:access",
    list: async () => {
      const rows = await one(await api.GET("/api/v1/subscriptions"));
      const content = (rows ?? []) as Row[];
      return { content, page: 0, size: content.length, totalElements: content.length, totalPages: 1 };
    },
    columns: cols(
      idCol,
      { key: "userId", label: "User" },
      { key: "eventType", label: "Event" },
      { key: "channel", label: "Channel" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
      createdCol,
    ),
  },

  systemConfigs: {
    id: "system-configs",
    title: "System Configs",
    singular: "Config",
    permission: "system-configs:read",
    searchable: true,
    list: async () => {
      const rows = (await one(await api.GET("/api/v1/system-configs"))) as unknown as Row[];
      const content = rows ?? [];
      return { content, page: 0, size: content.length, totalElements: content.length, totalPages: 1 };
    },
    columns: cols(idCol, { key: "configKey", label: "Key" }, { key: "configValue", label: "Value" }, createdCol),
  },

  taxCategories: {
    id: "tax-categories",
    title: "Tax Categories",
    singular: "Tax category",
    permission: "tax:read",
    searchable: true,
    list: async () => {
      const rows = (await one(await api.GET("/api/v1/tax/categories"))) as unknown as Row[];
      const content = rows ?? [];
      return { content, page: 0, size: content.length, totalElements: content.length, totalPages: 1 };
    },
    columns: cols(idCol, { key: "code", label: "Code" }, { key: "name", label: "Name" }, createdCol),
  },

  accountGroups: {
    id: "accounting/account-groups",
    title: "Account Groups",
    singular: "Account group",
    permission: "accounting:read",
    searchable: true,
    list: async (q) =>
      paged(
        await api.GET("/api/v1/accounting/account-groups", {
          params: { query: { search: q.search, page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "groupType", label: "Type" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
    ),
  },

  accounts: {
    id: "accounting/accounts",
    title: "Chart of Accounts",
    singular: "Account",
    permission: "accounting:read",
    searchable: true,
    list: async (q) =>
      paged(
        await api.GET("/api/v1/accounting/accounts", {
          params: { query: { page: q.page, size: q.size } },
        }),
      ),
    columns: cols(
      idCol,
      { key: "code", label: "Code" },
      { key: "name", label: "Name" },
      { key: "accountType", label: "Type" },
      { key: "currency", label: "Currency" },
      { key: "active", label: "Status", render: (r) => statusBadge(r.active) },
    ),
  },

  journalEntries: {
    id: "accounting/journal-entries",
    title: "Journal Entries",
    singular: "Journal entry",
    permission: "accounting:read",
    list: async (q) =>
      paged(
        await api.GET("/api/v1/accounting/journal-entries", { params: { query: { page: q.page, size: q.size } } }),
      ),
    columns: cols(
      idCol,
      { key: "entryNo", label: "Entry no" },
      { key: "entryDate", label: "Date", render: (r) => ago(r.entryDate as string | null) },
      { key: "sourceType", label: "Source" },
      { key: "status", label: "Status", render: (r) => statusBadge(r.status) },
    ),
  },

  weighing: {
    id: "weighing",
    title: "Weighing Records",
    singular: "Weighing record",
    permission: "weighing:read",
    searchable: true,
    list: async (q) =>
      paged(
        await api.GET("/api/v1/weighing", { params: { query: { search: q.search, page: q.page, size: q.size } } }),
      ),
    columns: cols(
      idCol,
      { key: "ticketNumber", label: "Ticket" },
      { key: "vehicleNumber", label: "Vehicle" },
      { key: "material", label: "Material" },
      { key: "grossWeight", label: "Gross", align: "right", render: (r) => num(r.grossWeight as number, 3) },
      { key: "netWeight", label: "Net", align: "right", render: (r) => num(r.netWeight as number, 3) },
      createdCol,
    ),
  },
};

export { PAGE, money, num };
