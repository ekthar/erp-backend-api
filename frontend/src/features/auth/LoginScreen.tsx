import { useState } from "react";
import { useNavigate } from "react-router";
import { login, loginChallenge, verifyTwoFactor, tokenStore, type AuthTokens } from "@/lib/auth-tokens";
import { Button, TextField } from "@/components/ui";

export function LoginScreen() {
  const navigate = useNavigate();
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [challenge, setChallenge] = useState<string | null>(null);
  const [code, setCode] = useState("");
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const finish = (tokens: AuthTokens) => {
    tokenStore.save(tokens.accessToken, tokens.refreshToken);
    navigate("/", { replace: true });
    // Full reload so every provider re-reads the token store once.
    window.location.reload();
  };

  const submit = async (event: React.FormEvent) => {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      if (challenge) {
        finish(await verifyTwoFactor(challenge, code));
      } else {
        const result = await login(identifier.trim(), password);
        if (loginChallenge.isChallenge(result)) {
          setChallenge(result.challengeRef);
        } else {
          finish(result);
        }
      }
    } catch (loginError) {
      setError(String(loginError instanceof Error ? loginError.message : loginError));
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="flex min-h-screen items-center justify-center bg-recessed px-4">
      <div className="w-full max-w-sm">
        <div className="mb-8 text-center">
          <div className="mx-auto mb-4 flex h-12 w-12 items-center justify-center rounded-apple-lg bg-invert text-[18px] font-bold text-invert-text">
            R
          </div>
          <h1 className="text-[22px] font-semibold tracking-tight">Sign in to Ruledbook</h1>
          <p className="mt-1 text-[13px] text-secondary">Enterprise resource planning console</p>
        </div>
        <form
          onSubmit={submit}
          className="rounded-apple-lg border border-line bg-surface p-6 shadow-[var(--shadow)]"
        >
          {!challenge ? (
            <div className="space-y-4">
              <label className="block">
                <span className="mb-1.5 block text-[12px] font-medium text-secondary">
                  Username, email or phone
                </span>
                <TextField
                  autoFocus
                  value={identifier}
                  onChange={(event) => setIdentifier(event.target.value)}
                  autoComplete="username"
                />
              </label>
              <label className="block">
                <span className="mb-1.5 block text-[12px] font-medium text-secondary">Password</span>
                <TextField
                  type="password"
                  value={password}
                  onChange={(event) => setPassword(event.target.value)}
                  autoComplete="current-password"
                />
              </label>
            </div>
          ) : (
            <div className="space-y-4">
              <p className="text-[13px] text-secondary">
                Enter the verification code sent to you.
              </p>
              <label className="block">
                <span className="mb-1.5 block text-[12px] font-medium text-secondary">Code</span>
                <TextField
                  autoFocus
                  value={code}
                  onChange={(event) => setCode(event.target.value)}
                  inputMode="numeric"
                />
              </label>
            </div>
          )}
          {error && <p className="mt-3 text-[12px] text-secondary">{error}</p>}
          <Button type="submit" variant="primary" disabled={busy} className="mt-5 w-full">
            {busy ? "Signing in…" : challenge ? "Verify" : "Sign in"}
          </Button>
        </form>
      </div>
    </div>
  );
}
