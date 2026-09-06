import type { SVGProps } from "react";

/** Minimal monochrome icon set, SF-Symbols spirit: 1.5px stroke, round caps. */

function base(size: number | undefined): SVGProps<SVGSVGElement> {
  return {
    width: size ?? 18,
    height: size ?? 18,
    viewBox: "0 0 24 24",
    fill: "none",
    stroke: "currentColor",
    strokeWidth: 1.5,
    strokeLinecap: "round",
    strokeLinejoin: "round",
    "aria-hidden": true,
  };
}

export type IconName =
  | "dashboard"
  | "customers"
  | "product"
  | "sale"
  | "purchasing"
  | "inventory"
  | "accounting"
  | "tax"
  | "pricing"
  | "promotion"
  | "coupon"
  | "payment"
  | "employee"
  | "user"
  | "store"
  | "organization"
  | "register"
  | "license"
  | "task"
  | "restaurant"
  | "servicejob"
  | "weighing"
  | "sync"
  | "outbox"
  | "report"
  | "config"
  | "search"
  | "chevronRight"
  | "chevronDown"
  | "chevronLeft"
  | "plus"
  | "close"
  | "check"
  | "sun"
  | "moon"
  | "logout"
  | "dots"
  | "warning"
  | "inbox";

export function Icon({
  name,
  size,
  className,
}: {
  name: IconName;
  size?: number;
  className?: string;
}) {
  return <svg {...base(size)} className={className}>{PATHS[name]}</svg>;
}

const PATHS: Record<IconName, React.ReactNode> = {
  dashboard: (
    <>
      <rect x="3.5" y="3.5" width="7" height="9" rx="1.5" />
      <rect x="13.5" y="3.5" width="7" height="5" rx="1.5" />
      <rect x="3.5" y="15.5" width="7" height="5" rx="1.5" />
      <rect x="13.5" y="11.5" width="7" height="9" rx="1.5" />
    </>
  ),
  customers: (
    <>
      <circle cx="9" cy="8" r="3.5" />
      <path d="M3.5 20c.5-3.5 2.8-5.5 5.5-5.5s5 2 5.5 5.5" />
      <path d="M15.5 4.6a3.5 3.5 0 0 1 0 6.8M17 14.7c2 .7 3.2 2.4 3.5 5.3" />
    </>
  ),
  product: (
    <>
      <path d="M12 3 20 7.5v9L12 21 4 16.5v-9L12 3Z" />
      <path d="M4 7.5 12 12l8-4.5M12 12v9" />
    </>
  ),
  sale: (
    <>
      <path d="M6 3.5h12l-1.5 5a4.5 4.5 0 0 1-9 0L6 3.5Z" />
      <path d="M8.5 12v6a2.5 2.5 0 0 0 2.5 2.5h2A2.5 2.5 0 0 0 15.5 18v-6" />
    </>
  ),
  purchasing: (
    <>
      <path d="M4 5h2l2.2 10.5h9.3L20 8H7" />
      <circle cx="9.5" cy="19" r="1.4" />
      <circle cx="16.5" cy="19" r="1.4" />
    </>
  ),
  inventory: (
    <>
      <rect x="3.5" y="4" width="7.5" height="7" rx="1.2" />
      <rect x="13" y="4" width="7.5" height="7" rx="1.2" />
      <rect x="3.5" y="13" width="7.5" height="7" rx="1.2" />
      <rect x="13" y="13" width="7.5" height="7" rx="1.2" />
    </>
  ),
  accounting: (
    <>
      <rect x="4" y="3.5" width="16" height="17" rx="2" />
      <path d="M8 8h8M8 12h8M8 16h4" />
    </>
  ),
  tax: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <path d="m8.5 15.5 7-7M9.2 9.2h.01M14.8 14.8h.01" />
    </>
  ),
  pricing: (
    <>
      <path d="M20 12.5 12.5 20a2 2 0 0 1-2.8 0L4 14.3V4h10.3L20 9.7a2 2 0 0 1 0 2.8Z" />
      <circle cx="8.5" cy="8.5" r="1.3" />
    </>
  ),
  promotion: (
    <>
      <path d="M4 11 13 4v16L4 13v-2Z" />
      <path d="M13 8.5c3 0 4.5 1.6 4.5 3.5s-1.5 3.5-4.5 3.5M8 13.5 9.5 20" />
    </>
  ),
  coupon: (
    <>
      <path d="M4 8a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v2.5a1.5 1.5 0 0 0 0 3V16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2v-2.5a1.5 1.5 0 0 0 0-3V8Z" />
      <path d="M14 6v12" strokeDasharray="2.5 2.5" />
    </>
  ),
  payment: (
    <>
      <rect x="3.5" y="5.5" width="17" height="13" rx="2" />
      <path d="M3.5 10h17M7 15h4" />
    </>
  ),
  employee: (
    <>
      <circle cx="12" cy="7.5" r="3.5" />
      <path d="M5 20.5c.7-4 3.5-6 7-6s6.3 2 7 6" />
    </>
  ),
  user: (
    <>
      <circle cx="12" cy="8" r="4" />
      <path d="M4.5 20.5c.8-4.2 3.8-6.5 7.5-6.5s6.7 2.3 7.5 6.5" />
    </>
  ),
  store: (
    <>
      <path d="M4 9.5 5.5 4h13L20 9.5M4 9.5v10h16v-10M4 9.5h16M9.5 19.5v-6h5v6" />
    </>
  ),
  organization: (
    <>
      <rect x="5" y="3.5" width="14" height="17" rx="1.5" />
      <path d="M9 7.5h6M9 11h6M9 14.5h6M12 20.5v-3" />
    </>
  ),
  register: (
    <>
      <rect x="4" y="8" width="16" height="12" rx="2" />
      <path d="M8 8V5.5A1.5 1.5 0 0 1 9.5 4h5A1.5 1.5 0 0 1 16 5.5V8M8 13h8M8 16.5h4" />
    </>
  ),
  license: (
    <>
      <rect x="3.5" y="6" width="17" height="12" rx="2" />
      <circle cx="8" cy="12" r="2" />
      <path d="M13 10.5h5M13 13.5h3" />
    </>
  ),
  task: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="2" />
      <path d="m8.5 12 2.5 2.5 4.5-5" />
    </>
  ),
  restaurant: (
    <>
      <circle cx="12" cy="12" r="8.5" />
      <circle cx="12" cy="12" r="4.5" />
    </>
  ),
  servicejob: (
    <>
      <path d="M14.5 6.5a4 4 0 0 0-5.4 5L4 16.6V20h3.4l5.1-5.1a4 4 0 0 0 5-5.4L14.6 12l-2.5-2.5 2.4-3Z" />
    </>
  ),
  weighing: (
    <>
      <rect x="4" y="4" width="16" height="16" rx="2" />
      <path d="M12 4a8 8 0 0 1 4.6 1.5L12 12l-4.6-6.5A8 8 0 0 1 12 4Z" />
    </>
  ),
  sync: (
    <>
      <path d="M20 12a8 8 0 0 1-13.7 5.6M4 12a8 8 0 0 1 13.7-5.6" />
      <path d="M17.5 3v3.5H14M6.5 21v-3.5H10" />
    </>
  ),
  outbox: (
    <>
      <path d="M4 13.5V19a1.5 1.5 0 0 0 1.5 1.5h13A1.5 1.5 0 0 0 20 19v-5.5" />
      <path d="M4 13.5 8 9h8l4 4.5M12 14V4m0 0L8.5 7.5M12 4l3.5 3.5" />
    </>
  ),
  report: (
    <>
      <path d="M5 20V4m0 16h14" />
      <path d="M8.5 16v-5M12.5 16V8M16.5 16v-3" />
    </>
  ),
  config: (
    <>
      <circle cx="12" cy="12" r="3" />
      <path d="M12 3.5v2.5M12 18v2.5M4.9 7.8l2.2 1.3M16.9 14.9l2.2 1.3M4.9 16.2l2.2-1.3M16.9 9.1l2.2-1.3" />
    </>
  ),
  search: (
    <>
      <circle cx="11" cy="11" r="6.5" />
      <path d="m16 16 4.5 4.5" />
    </>
  ),
  chevronRight: <path d="m9 5 7 7-7 7" />,
  chevronDown: <path d="m5 9 7 7 7-7" />,
  chevronLeft: <path d="m15 5-7 7 7 7" />,
  plus: <path d="M12 5v14M5 12h14" />,
  close: <path d="m6 6 12 12M18 6 6 18" />,
  check: <path d="m5 12.5 4.5 4.5L19 7.5" />,
  sun: (
    <>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2.5V5M12 19v2.5M2.5 12H5M19 12h2.5M4.9 4.9 6.7 6.7M17.3 17.3l1.8 1.8M4.9 19.1l1.8-1.8M17.3 6.7l1.8-1.8" />
    </>
  ),
  moon: <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4 8.5 8.5 0 1 0 20 14.5Z" />,
  logout: (
    <>
      <path d="M14 4h4.5A1.5 1.5 0 0 1 20 5.5v13a1.5 1.5 0 0 1-1.5 1.5H14" />
      <path d="M10 8 6 12l4 4M6 12h9" />
    </>
  ),
  dots: (
    <>
      <circle cx="5.5" cy="12" r="1.2" fill="currentColor" stroke="none" />
      <circle cx="12" cy="12" r="1.2" fill="currentColor" stroke="none" />
      <circle cx="18.5" cy="12" r="1.2" fill="currentColor" stroke="none" />
    </>
  ),
  warning: (
    <>
      <path d="M12 4 21 19.5H3L12 4Z" />
      <path d="M12 10v4.5M12 17.2h.01" />
    </>
  ),
  inbox: (
    <>
      <path d="M4 13.5 7 5.5h10l3 8v5a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 18.5v-5Z" />
      <path d="M4 13.5h4.5l1.5 2h4l1.5-2H20" />
    </>
  ),
};
