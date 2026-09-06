import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import { tokenStore, type AuthTokens } from "./auth-tokens";

/**
 * Auth endpoints are the one part of the API the committed SDK cannot type strongly
 * (springdoc emits the polymorphic login response as a bare object), so this module
 * talks to /api/v1/auth/* with explicit local types over plain fetch. Everything else
 * goes through the generated SDK client.
 */

export interface CurrentUser {
  userId: number;
  organizationId: number;
  activeStoreId: number | null;
  roles: string[];
  permissions: string[];
}

async function authFetch<T>(path: string, body?: unknown): Promise<T> {
  const response = await fetch(path, {
    method: body === undefined ? "GET" : "POST",
    headers: {
      ...(body === undefined ? {} : { "Content-Type": "application/json" }),
      ...(tokenStore.access() ? { Authorization: `Bearer ${tokenStore.access()}` } : {}),
    },
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try {
      const payload = (await response.json()) as { message?: string };
      if (payload.message) message = payload.message;
    } catch {
      /* non-JSON error body */
    }
    if (response.status === 401 && !path.endsWith("/login")) {
      tokenStore.clear();
      window.dispatchEvent(new Event("erp:unauthorized"));
    }
    throw new Error(message);
  }
  return (await response.json()) as T;
}

export async function refreshAccessToken(): Promise<boolean> {
  const refreshToken = tokenStore.refresh();
  if (!refreshToken) return false;
  try {
    const response = await fetch("/api/v1/auth/refresh", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ refreshToken }),
    });
    if (!response.ok) return false;
    const tokens = (await response.json()) as AuthTokens;
    tokenStore.save(tokens.accessToken, tokens.refreshToken);
    return true;
  } catch {
    return false;
  }
}

export async function logout() {
  const refreshToken = tokenStore.refresh();
  try {
    if (refreshToken) await authFetch("/api/v1/auth/logout", { refreshToken });
  } finally {
    tokenStore.clear();
  }
}

interface AuthState {
  user: CurrentUser | null;
  loading: boolean;
  can: (permission: string) => boolean;
  refreshUser: () => Promise<void>;
  signOut: () => Promise<void>;
}

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<CurrentUser | null>(null);
  const [loading, setLoading] = useState<boolean>(!!tokenStore.access());

  const refreshUser = useCallback(async () => {
    if (!tokenStore.access()) {
      setUser(null);
      return;
    }
    try {
      setUser(await authFetch<CurrentUser>("/api/v1/auth/me"));
    } catch {
      setUser(null);
    }
  }, []);

  useEffect(() => {
    const onUnauthorized = () => {
      tokenStore.clear();
      setUser(null);
    };
    window.addEventListener("erp:unauthorized", onUnauthorized);
    void refreshUser().finally(() => setLoading(false));
    return () => window.removeEventListener("erp:unauthorized", onUnauthorized);
  }, [refreshUser]);

  const signOut = useCallback(async () => {
    await logout();
    setUser(null);
  }, []);

  const can = useCallback(
    (permission: string) => !!user && user.permissions.includes(permission),
    [user],
  );

  const value = useMemo<AuthState>(
    () => ({ user, loading, can, refreshUser, signOut }),
    [user, loading, can, refreshUser, signOut],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthState {
  const context = useContext(AuthContext);
  if (!context) throw new Error("useAuth must be used inside AuthProvider");
  return context;
}
