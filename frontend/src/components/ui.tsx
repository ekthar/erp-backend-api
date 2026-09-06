import type {
  ButtonHTMLAttributes,
  InputHTMLAttributes,
  ReactNode,
  SelectHTMLAttributes,
  TextareaHTMLAttributes,
} from "react";
import { useEffect, useState } from "react";
import { Icon, type IconName } from "./icons";

/* ---------- Button ---------- */

type ButtonVariant = "primary" | "secondary" | "ghost" | "plain";

export function Button({
  variant = "secondary",
  icon,
  children,
  className = "",
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & {
  variant?: ButtonVariant;
  icon?: IconName;
}) {
  const styles: Record<ButtonVariant, string> = {
    primary:
      "bg-invert text-invert-text border border-transparent hover:opacity-85 active:opacity-75",
    secondary:
      "bg-surface text-text border border-line-strong hover:bg-recessed active:bg-fill",
    ghost: "bg-transparent text-secondary border border-transparent hover:bg-fill hover:text-text",
    plain: "bg-transparent text-text border border-transparent hover:bg-fill",
  };
  return (
    <button
      {...rest}
      className={`inline-flex h-9 items-center justify-center gap-1.5 rounded-[10px] px-3.5 text-[13px] font-medium transition-[opacity,background-color] duration-150 disabled:pointer-events-none disabled:opacity-40 ${styles[variant]} ${className}`}
    >
      {icon && <Icon name={icon} size={15} />}
      {children}
    </button>
  );
}

export function IconButton({
  icon,
  label,
  className = "",
  ...rest
}: ButtonHTMLAttributes<HTMLButtonElement> & { icon: IconName; label: string }) {
  return (
    <button
      {...rest}
      aria-label={label}
      title={label}
      className={`inline-flex h-8 w-8 items-center justify-center rounded-full text-secondary transition-colors duration-150 hover:bg-fill hover:text-text ${className}`}
    >
      <Icon name={icon} />
    </button>
  );
}

/* ---------- Fields ---------- */

export function Field({
  label,
  error,
  children,
}: {
  label: string;
  error?: string;
  children: ReactNode;
}) {
  return (
    <label className="block">
      <span className="mb-1.5 block text-[12px] font-medium text-secondary">{label}</span>
      {children}
      {error && <span className="mt-1 block text-[12px] text-secondary">{error}</span>}
    </label>
  );
}

const fieldClasses =
  "w-full rounded-[10px] border border-line-strong bg-surface px-3 py-2 text-[13px] text-text placeholder:text-tertiary transition-colors duration-150 focus:border-line-strong focus:outline-none focus:ring-2 focus:ring-fill";

export function TextField({ className = "", ...rest }: InputHTMLAttributes<HTMLInputElement>) {
  return <input {...rest} className={`${fieldClasses} ${className}`} />;
}

export function TextArea({ className = "", ...rest }: TextareaHTMLAttributes<HTMLTextAreaElement>) {
  return <textarea {...rest} className={`${fieldClasses} min-h-20 ${className}`} />;
}

export function SelectField({
  className = "",
  children,
  ...rest
}: SelectHTMLAttributes<HTMLSelectElement>) {
  return (
    <select {...rest} className={`${fieldClasses} appearance-none pr-8 ${className}`}>
      {children}
    </select>
  );
}

/* ---------- Switch ---------- */

export function Switch({
  checked,
  onChange,
  label,
}: {
  checked: boolean;
  onChange: (checked: boolean) => void;
  label: string;
}) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={label}
      onClick={() => onChange(!checked)}
      className={`relative h-[26px] w-[44px] rounded-full border transition-colors duration-150 ${
        checked ? "border-transparent bg-invert" : "border-line-strong bg-fill"
      }`}
    >
      <span
        className={`absolute top-1/2 h-[20px] w-[20px] -translate-y-1/2 rounded-full bg-bg shadow-sm transition-[left] duration-150 ${
          checked ? "left-[21px]" : "left-[2px]"
        }`}
      />
    </button>
  );
}

/* ---------- Badge ---------- */

export function Badge({
  children,
  tone = "neutral",
}: {
  children: ReactNode;
  tone?: "neutral" | "quiet" | "emphasis";
}) {
  const tones = {
    neutral: "bg-fill text-text border-transparent",
    quiet: "bg-transparent text-secondary border-line",
    emphasis: "bg-invert text-invert-text border-transparent",
  };
  return (
    <span
      className={`inline-flex items-center rounded-full border px-2 py-0.5 text-[11px] font-medium ${tones[tone]}`}
    >
      {children}
    </span>
  );
}

/* ---------- Card ---------- */

export function Card({
  title,
  action,
  children,
  className = "",
}: {
  title?: string;
  action?: ReactNode;
  children: ReactNode;
  className?: string;
}) {
  return (
    <section
      className={`rounded-apple-lg border border-line bg-surface ${className}`}
    >
      {(title || action) && (
        <header className="flex items-center justify-between px-4 pt-3.5 pb-2">
          {title && <h2 className="text-[13px] font-semibold text-text">{title}</h2>}
          {action}
        </header>
      )}
      <div className="px-4 pb-4">{children}</div>
    </section>
  );
}

/* ---------- Skeleton / EmptyState ---------- */

export function Skeleton({ className = "" }: { className?: string }) {
  return <div className={`skeleton ${className}`} />;
}

export function EmptyState({
  icon = "inbox",
  title,
  hint,
}: {
  icon?: IconName;
  title: string;
  hint?: string;
}) {
  return (
    <div className="flex flex-col items-center justify-center gap-2 py-16 text-center">
      <div className="flex h-12 w-12 items-center justify-center rounded-full bg-recessed text-tertiary">
        <Icon name={icon} size={22} />
      </div>
      <p className="text-[14px] font-medium text-text">{title}</p>
      {hint && <p className="max-w-sm text-[12px] text-secondary">{hint}</p>}
    </div>
  );
}

/* ---------- Toast ---------- */

export function Toast({ message, onDone }: { message: string | null; onDone: () => void }) {
  const [visible, setVisible] = useState(false);
  useEffect(() => {
    if (!message) return;
    setVisible(true);
    const timer = setTimeout(() => {
      setVisible(false);
      onDone();
    }, 3200);
    return () => clearTimeout(timer);
  }, [message, onDone]);

  if (!message) return null;
  return (
    <div
      className={`fixed bottom-6 left-1/2 z-50 -translate-x-1/2 rounded-full border border-line bg-invert px-4 py-2 text-[13px] font-medium text-invert-text shadow transition-opacity duration-200 ${
        visible ? "opacity-100" : "opacity-0"
      }`}
      role="status"
    >
      {message}
    </div>
  );
}

export function useToast(): [string | null, (message: string) => void, () => void] {
  const [message, setMessage] = useState<string | null>(null);
  return [message, setMessage, () => setMessage(null)];
}

/* ---------- Modal ---------- */

export function Modal({
  open,
  title,
  onClose,
  children,
  wide = false,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
  wide?: boolean;
}) {
  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div className="fixed inset-0 z-40 flex items-start justify-center overflow-y-auto bg-overlay p-4 pt-[8vh]">
      <div
        role="dialog"
        aria-modal="true"
        aria-label={title}
        className={`w-full ${wide ? "max-w-2xl" : "max-w-md"} rounded-apple-lg border border-line bg-surface`}
      >
        <header className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="text-[15px] font-semibold">{title}</h2>
          <IconButton icon="close" label="Close" onClick={onClose} />
        </header>
        <div className="p-5">{children}</div>
      </div>
    </div>
  );
}

/* ---------- Sheet (right slide-over detail) ---------- */

export function Sheet({
  open,
  title,
  onClose,
  children,
}: {
  open: boolean;
  title: string;
  onClose: () => void;
  children: ReactNode;
}) {
  useEffect(() => {
    if (!open) return;
    const onKey = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, onClose]);

  if (!open) return null;
  return (
    <div className="fixed inset-0 z-40 flex justify-end bg-overlay" onClick={onClose}>
      <aside
        role="dialog"
        aria-modal="true"
        aria-label={title}
        onClick={(event) => event.stopPropagation()}
        className="flex h-full w-full max-w-lg flex-col border-l border-line bg-surface"
      >
        <header className="flex items-center justify-between border-b border-line px-5 py-3.5">
          <h2 className="text-[15px] font-semibold">{title}</h2>
          <IconButton icon="close" label="Close" onClick={onClose} />
        </header>
        <div className="flex-1 overflow-y-auto p-5">{children}</div>
      </aside>
    </div>
  );
}

/* ---------- Tabs ---------- */

export function Tabs<T extends string>({
  tabs,
  active,
  onChange,
}: {
  tabs: { id: T; label: string }[];
  active: T;
  onChange: (id: T) => void;
}) {
  return (
    <div className="flex items-center gap-1 rounded-full border border-line bg-recessed p-1" role="tablist">
      {tabs.map((tab) => (
        <button
          key={tab.id}
          role="tab"
          aria-selected={active === tab.id}
          onClick={() => onChange(tab.id)}
          className={`h-7 rounded-full px-3.5 text-[12px] font-medium transition-colors duration-150 ${
            active === tab.id ? "bg-surface text-text shadow-sm" : "text-secondary hover:text-text"
          }`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  );
}

/* ---------- KeyValueList (detail views) ---------- */

export function KeyValueList({ items }: { items: [string, ReactNode][] }) {
  return (
    <dl className="divide-y divide-line">
      {items.map(([key, value]) => (
        <div key={key} className="flex items-baseline justify-between gap-6 py-2.5">
          <dt className="shrink-0 text-[12px] text-secondary">{key}</dt>
          <dd className="min-w-0 break-words text-right text-[13px] text-text">{value}</dd>
        </div>
      ))}
    </dl>
  );
}

/* ---------- SegmentedControl ---------- */

export function SegmentedControl<T extends string>({
  options,
  value,
  onChange,
}: {
  options: { id: T; label: string }[];
  value: T;
  onChange: (value: T) => void;
}) {
  return (
    <div className="inline-flex rounded-full border border-line bg-recessed p-0.5">
      {options.map((option) => (
        <button
          key={option.id}
          onClick={() => onChange(option.id)}
          aria-pressed={value === option.id}
          className={`h-7 rounded-full px-3 text-[12px] font-medium transition-colors duration-150 ${
            value === option.id ? "bg-surface text-text shadow-sm" : "text-secondary hover:text-text"
          }`}
        >
          {option.label}
        </button>
      ))}
    </div>
  );
}

/* ---------- StatTile (dashboard) ---------- */

export function StatTile({
  label,
  value,
  hint,
}: {
  label: string;
  value: ReactNode;
  hint?: string;
}) {
  return (
    <div className="rounded-apple-lg border border-line bg-surface px-4 py-3.5">
      <p className="text-[12px] text-secondary">{label}</p>
      <p className="tabular mt-1 text-[26px] font-semibold leading-none text-text">{value}</p>
      {hint && <p className="mt-1.5 text-[11px] text-tertiary">{hint}</p>}
    </div>
  );
}
