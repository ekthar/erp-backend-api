import { useCallback, useSyncExternalStore } from "react";

export type ThemePreference = "light" | "dark" | "auto";

const STORAGE_KEY = "erp.theme";

let current: ThemePreference = load();

function load(): ThemePreference {
  const stored = localStorage.getItem(STORAGE_KEY) as ThemePreference | null;
  return stored === "light" || stored === "dark" || stored === "auto" ? stored : "auto";
}

const listeners = new Set<() => void>();

function apply() {
  const prefersDark = window.matchMedia("(prefers-color-scheme: dark)").matches;
  const dark = current === "dark" || (current === "auto" && prefersDark);
  document.documentElement.classList.toggle("dark", dark);
}

function subscribe(listener: () => void) {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

apply();
window.matchMedia("(prefers-color-scheme: dark)").addEventListener("change", apply);

export function useTheme() {
  const preference = useSyncExternalStore(
    subscribe,
    () => current,
    () => current,
  );

  const setTheme = useCallback((next: ThemePreference) => {
    current = next;
    localStorage.setItem(STORAGE_KEY, next);
    apply();
    listeners.forEach((listener) => listener());
  }, []);

  const isDark =
    preference === "dark" ||
    (preference === "auto" && window.matchMedia("(prefers-color-scheme: dark)").matches);

  return { preference, setTheme, isDark };
}
