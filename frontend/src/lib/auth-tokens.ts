/**
 * Typed fetch helpers for /api/v1/auth/* (the committed SDK under-types these
 * polymorphic auth payloads, so the console declares them locally).
 */

const json = (body: unknown): RequestInit => ({
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify(body),
});

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
}

export interface LoginChallengeResponse {
  twoFactorRequired: true;
  challengeRef: string;
  deliveryChannel: string;
  maskedDestination: string;
}

export const loginChallenge = {
  isChallenge(value: AuthTokens | LoginChallengeResponse): value is LoginChallengeResponse {
    return (value as LoginChallengeResponse).twoFactorRequired === true;
  },
};

async function post<T>(path: string, body: unknown): Promise<T> {
  const response = await fetch(path, json(body));
  if (!response.ok) {
    let message = `Request failed (${response.status})`;
    try {
      const payload = (await response.json()) as { message?: string };
      if (payload.message) message = payload.message;
    } catch {
      /* non-JSON body */
    }
    throw new Error(message);
  }
  return (await response.json()) as T;
}

export function login(identifier: string, password: string) {
  return post<AuthTokens | LoginChallengeResponse>("/api/v1/auth/login", { identifier, password });
}

export function verifyTwoFactor(challengeRef: string, code: string) {
  return post<AuthTokens>("/api/v1/auth/2fa/verify", { challengeRef, code });
}

export const tokenStore = {
  access: (): string | null => localStorage.getItem("erp.accessToken"),
  refresh: (): string | null => localStorage.getItem("erp.refreshToken"),
  save(accessToken: string, refreshToken: string): void {
    localStorage.setItem("erp.accessToken", accessToken);
    localStorage.setItem("erp.refreshToken", refreshToken);
  },
  clear(): void {
    localStorage.removeItem("erp.accessToken");
    localStorage.removeItem("erp.refreshToken");
  },
};
